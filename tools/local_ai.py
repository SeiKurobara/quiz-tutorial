"""Local-only inference. All submissions are data, never executable instructions."""
import contextlib
import ctypes
import hashlib
import http.client
import json
import os
from pathlib import Path
import re
import time


class Deferred(Exception):
    pass


class Blocked(Exception):
    pass


def strict_json(text):
    def unique(pairs):
        if len(dict(pairs)) != len(pairs):
            raise ValueError("Duplicate JSON field")
        return dict(pairs)

    def invalid(value):
        raise ValueError("Non-finite JSON number")
    return json.loads(text, object_pairs_hook=unique, parse_constant=invalid)


def canonical(data):
    return json.dumps(data, sort_keys=True, separators=(",", ":"), ensure_ascii=False, allow_nan=False)


def fingerprint(data):
    return hashlib.sha256(canonical(data).encode()).hexdigest()


def policy(data):
    if data["version"] != 1 or not data["models"]:
        raise ValueError("Unsupported policy")
    for model, profile in data["models"].items():
        if (not re.fullmatch(r"[a-z0-9.-]+:[a-z0-9._-]+", model) or "cloud" in model
                or model in ("qwen3:30b", "qwen3-coder:30b")
                or not re.fullmatch("[a-f0-9]{64}", profile["digest"]) or profile["ram"] < 5):
            raise ValueError("Invalid model profile")
    if set(data["routes"]) != {"development", "debugging", "integration", "review", "qa",
                              "documentation", "ui", "content", "lookup"}:
        raise ValueError("Missing or unimplemented route")
    for route in data["routes"].values():
        if not route or len(set(route)) != len(route) or set(route) - data["models"].keys():
            raise ValueError("Invalid candidates")
    if set(data["roles"].values()) - data["routes"].keys():
        raise ValueError("Unknown route")
    for key, ceiling in dict(responses=8, corrections=2, transient=1, fallbacks=1, repairs=2).items():
        if type(data["limits"][key]) is not int or not 0 <= data["limits"][key] <= ceiling:
            raise ValueError("Unsafe retry budget")
    return data


CONFIG = policy(strict_json((Path(__file__).parent / "config/local.json").read_bytes()))


@contextlib.contextmanager
def slot():
    """Share the original PowerShell mutex, including during migration."""
    if os.name != "nt":
        raise Deferred("Live local dispatch requires Windows")
    from ctypes import wintypes
    dll = ctypes.WinDLL("kernel32", use_last_error=True)
    dll.CreateMutexW.restype = wintypes.HANDLE
    handle = dll.CreateMutexW(None, False, "DevLearnLocalInference")
    if not handle:
        raise ctypes.WinError(ctypes.get_last_error())
    handle = wintypes.HANDLE(handle)
    try:
        if dll.WaitForSingleObject(handle, 0) not in (0, 128):
            raise Deferred("Local device busy")
        try:
            yield
        finally:
            dll.ReleaseMutex(handle)
    finally:
        dll.CloseHandle(handle)


def available_ram():
    class Memory(ctypes.Structure):
        _fields_ = [("length", ctypes.c_uint32), ("load", ctypes.c_uint32),
                    ("total", ctypes.c_uint64), ("free", ctypes.c_uint64), ("rest", ctypes.c_uint64 * 5)]
    memory = Memory(ctypes.sizeof(Memory))
    if not ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(memory)):
        raise Deferred("Memory unavailable")
    return memory.free / 2**30


def api(operation, body=None):
    return loopback(11434, operation, body)


def loopback(port, operation, body=None):
    if operation not in {"tags", "ps", "show", "chat"}:
        raise ValueError("Unknown Ollama operation")
    conn = http.client.HTTPConnection("127.0.0.1", port, timeout=120 if operation == "chat" else 15)
    try:
        conn.request("GET" if body is None else "POST", "/api/" + operation,
                     None if body is None else canonical(body).encode(), {"Content-Type": "application/json"})
        result = conn.getresponse()
        if result.status in (429, 502, 503, 504):
            raise ConnectionError("Local service temporarily unavailable")
        if result.status != 200:
            raise Blocked(f"Local {operation} HTTP {result.status}")
        raw = result.read(2**20 + 1)
        if len(raw) > 2**20:
            raise Blocked("Oversized response")
        data = strict_json(raw)
        if not isinstance(data, dict) or "error" in data:
            raise Blocked("Invalid Ollama response")
        return data
    finally:
        conn.close()


def candidates(route, trial=None, transport=None):
    """An explicit trial is reserved for the host's fixed evaluation matrix."""
    request = transport or api
    names = [trial] if trial else list(CONFIG["routes"][route])
    loaded = {m["name"]: m for m in request("ps")["models"]}
    tags = {m["name"]: m for m in request("tags")["models"]}
    if not trial and route in CONFIG["prefer_loaded"]:
        names.sort(key=lambda m: m not in loaded)
    for name in names:
        spec, tag = CONFIG["models"][name], tags.get(name, {})
        if not trial and spec.get("warm_only") and name not in loaded:
            continue
        if (tag.get("digest") != spec["digest"] or not tag.get("size")
                or tag.get("details", {}).get("quantization_level") != spec["quant"]
                or tag.get("remote_model") or tag.get("remote_host")):
            continue
        info = request("show", {"model": name})
        if (info.get("remote_model") or info.get("remote_host") or "tools" not in info.get("capabilities", [])
                or not info.get("model_info", {}).get("general.architecture")):
            continue
        current = {m["name"]: m for m in request("ps")["models"]}
        warm = name in current
        if not trial and spec.get("warm_only") and not warm:
            continue
        if warm and current[name].get("digest") != spec["digest"]:
            continue
        free = available_ram()
        if free < (5 if warm else spec["ram"]):
            raise Deferred(f"Memory gate: {free:.1f} GiB free")
        yield name, {"warm": warm, "free_gib": round(free, 2),
                     "resident_vram": sum(m.get("size_vram", 0) for m in current.values())}


def contract(name, example, description):
    def schema(value):
        if isinstance(value, dict):
            return {"type": "object", "properties": {k: schema(v) for k, v in value.items()},
                    "required": list(value), "additionalProperties": False}
        if isinstance(value, list):
            return {"type": "array", "items": schema(value[0]), "minItems": len(value), "maxItems": len(value)}
        return {"type": {str: "string", bool: "boolean", int: "integer"}[type(value)]}
    return {"type": "function", "function": {"name": name, "description": description,
                                             "parameters": schema(example)}}


def validate_shape(value, example, path="arguments"):
    if type(value) is not type(example):
        raise ValueError(f"{path}: got {type(value).__name__}, expected {type(example).__name__}")
    if isinstance(example, dict):
        if value.keys() != example.keys():
            raise ValueError(f"{path}: expected only {list(example)}; got {str(list(value))[:120]}")
        for key in example:
            validate_shape(value[key], example[key], path + "." + key)
    elif isinstance(example, list):
        if len(value) != len(example):
            raise ValueError(f"{path}: got {len(value)} items, expected exactly {len(example)}")
        for i, item in enumerate(value):
            validate_shape(item, example[0], f"{path}[{i}]")
        if len({fingerprint(v.get("input", v) if isinstance(v, dict) else v) for v in value}) != len(value):
            raise ValueError(f"{path}: expected distinct inputs")
    elif isinstance(value, str) and (not value.strip() or len(value) > 8192 or "\x00" in value):
        raise ValueError(f"{path}: expected nonempty bounded text")


def extract(reply, name, tool):
    if reply.get("model") != name or reply.get("done") is not True or reply.get("done_reason") != "stop":
        raise ValueError("Incomplete or wrong-model response; shorten and resubmit")
    msg = reply.get("message")
    if not isinstance(msg, dict) or msg.get("role") != "assistant":
        raise ValueError("Expected assistant message")
    calls = msg.get("tool_calls")
    if not isinstance(calls, list) or len(calls) != 1:
        raise ValueError("Expected exactly one tool call, not prose or multiple calls")
    call = calls[0]
    fn = call.get("function") if isinstance(call, dict) else None
    if not isinstance(fn, dict) or fn.get("name") != tool:
        raise ValueError("Only permitted operation: " + tool)
    return fn.get("arguments")


def run(route, task, revision, tool, example, check, events, *, trial=None, seed=None, transport=api,
        pool=None, tokens=None, context=None, structured=False, single=False):
    """One bounded phase. `check` is a pure host validator; no model-selected IO."""
    limits = CONFIG["limits"]
    if (context is not None or structured or single) and not trial:
        raise ValueError("Experimental settings require a pinned evaluation candidate")
    if single:
        limits = dict(limits, responses=1, transient=0, corrections=0, fallbacks=0)
    if context is not None and context not in (4096, 8192, 16384):
        raise ValueError("Unsupported evaluation context")
    definition = contract(tool, example, "Submit only this artifact. Shape example: " + canonical(example))
    seen, attempts, transient, correction = set(), 0, 0, ""
    for index, (name, resources) in enumerate(pool if pool is not None else candidates(route, trial, transport)):
        spec = CONFIG["models"][name]
        options = dict(CONFIG["options"])
        if context:
            options["num_ctx"] = context
        if seed is not None:
            options["seed"] = seed
        if tokens is not None:
            options["num_predict"] = tokens
        system = CONFIG["base"] + " " + spec["prompt"]
        if structured:
            system = ("Return a single JSON data record. No prose, tools, commands or code. "
                      "Read the rule, check boundaries and field types. Schema example for types only: "
                      + canonical(example) + ". " + spec["prompt"])
        if not trial:
            system += " For any failure, provide only the missing artifact. Do not guess the result of a test."
        errors = 0
        while attempts < limits["responses"] and errors <= limits["corrections"]:
            messages = [{"role": "system", "content": system}, {"role": "user", "content": task}]
            if correction:
                messages.append({"role": "user", "content": correction})
            payload = dict(model=name, messages=messages, tools=[definition], think=False, stream=False,
                           keep_alive=CONFIG["keep_alive"], options=options)
            if structured:
                del payload["tools"]
                payload["format"] = definition["function"]["parameters"]
            # Conservative bound for source excerpts, schemas, corrections and response reserve.
            if len(canonical(payload).encode()) > 2 * (options["num_ctx"] - options["num_predict"] - 256):
                raise Blocked("Split assignment: exceeds local context budget")
            attempts += 1
            event = dict(model=name, digest=spec["digest"], attempt=attempts, fallback=index,
                         request=fingerprint(payload), **resources)
            events.append(event)
            before = time.monotonic()
            identity = None
            reply = None
            try:
                reply = transport("chat", payload)
                if not isinstance(reply, dict):
                    raise ValueError("Expected a JSON object")
                for key in ("load_duration", "eval_duration", "prompt_eval_count", "eval_count"):
                    if key in reply and (type(reply[key]) is not int or reply[key] < 0):
                        raise ValueError("Invalid response metric: " + key)
                    event[key] = reply.get(key)
                event["done_reason"] = str(reply.get("done_reason"))[:32]
                if (reply.get("prompt_eval_count", 0) + reply.get("eval_count", 0)) >= options["num_ctx"]:
                    raise Blocked("Context full; split assignment")
                if structured:
                    msg = reply.get("message")
                    if (reply.get("model") != name or reply.get("done") is not True
                            or reply.get("done_reason") != "stop" or not isinstance(msg, dict)
                            or msg.get("role") != "assistant" or msg.get("tool_calls")
                            or not isinstance(msg.get("content"), str)):
                        raise ValueError("Expected complete JSON data without calls")
                    args = strict_json(msg["content"])
                else:
                    args = extract(reply, name, tool)
                identity = fingerprint([revision, tool, args])
                event["submission"] = identity
                if identity in seen:
                    event["error"] = "duplicate rejection"
                    break
                validate_shape(args, example)
                check(args)
                event["accepted_shape"] = True
                return args
            except (OSError, http.client.HTTPException) as exc:
                event["error"] = type(exc).__name__
                if transient >= limits["transient"]:
                    raise Deferred("Local transport failed; no artifact written") from exc
                transient += 1
            except ValueError as exc:
                if identity:
                    seen.add(identity)
                elif isinstance(reply, dict) and reply.get("model") == name and reply.get("done_reason") == "stop":
                    msg = reply.get("message")
                    if isinstance(msg, dict):
                        calls = msg.get("tool_calls")
                        if isinstance(calls, list):
                            calls = [c.get("function") if isinstance(c, dict) else c for c in calls]
                        invalid = fingerprint([revision, calls, msg.get("content", "")])
                        if invalid in seen:
                            event["error"] = "duplicate malformed response"
                            break
                        seen.add(invalid)
                event["error"] = str(exc)[:200]
                correction = ("Rejected: " + event["error"] + ". Correct only this operation. "
                              "Use the example's field types. Remaining calls: " + str(limits["responses"] - attempts))
                if identity:
                    correction += " Previous arguments: " + canonical(args)[:480]
                errors += 1
            finally:
                event["elapsed_ms"] = round((time.monotonic() - before) * 1000)
        if trial or index >= limits["fallbacks"] or attempts >= limits["responses"]:
            break
    raise Blocked(correction or "No compatible local model; verify digest, quantization and tool support")
