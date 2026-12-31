package com.devlearn.practice;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** A bounded teaching shell. Paths, users, processes and streams are data, never host resources. */
public final class LinuxSandbox {
    public static final String ROOT = "/home/student/project";
    private static final String LOG = "INFO ready\nERROR timeout\nINFO retry\nERROR offline\n";
    private static final int MAX_TEXT = 8192;
    private static final Pattern TOKEN = Pattern.compile(
            "\\G\\s*(>>|2>|[|<>]|\"[^\"\\p{Cntrl}]*\"|'[^'\\p{Cntrl}]*'|[a-zA-Z0-9_./=$:-]+)");
    public enum Mode {
        FREE("Sandbox","Explore the project. Select a file to inspect it, or try the example pipeline.",
                "ls -la\ncat app.log | grep ERROR | wc -l"),
        FILES("1 · Organize","Create docs, copy README.md to docs/start.md and enter docs. Keep the original.",
                "mkdir docs\ncp README.md docs/start.md\ncd docs"),
        ACCESS("2 · Permissions","Give student read and write access to secret.txt. Remove group and other access.",
                "ls -l\nchmod 600 secret.txt\ncat secret.txt"),
        STREAMS("3 · Filter logs","Save only the two ERROR lines from app.log in errors.txt, in their original order.",
                "cat app.log | grep ERROR > errors.txt\ncat errors.txt"),
        SHELL("4 · Environment","Export STAGE with value test. Write its expansion to stage.txt.",
                "export STAGE=test\necho $STAGE > stage.txt"),
        JOBS("5 · Processes","Stop the busy worker without stopping the shell or web service.",
                "ps\nkill 203\nps"),
        WEB("6 · Restore service","The web service is stopped. Inspect its journal, start it and save its active status in status.txt.",
                "journalctl -u web\nsystemctl start web\nsystemctl status web > status.txt"),
        REPORT("7 · Incident report","Create reports. Save the ERROR count in reports/count.txt and the active web status in reports/web.txt. Stop the worker.",
                "mkdir reports\ngrep ERROR app.log | wc -l > reports/count.txt\nsystemctl start web\nsystemctl status web > reports/web.txt\nkill 203");

        private final String title;
        public final String goal, guide;
        Mode(String title,String goal,String guide) { this.title=title; this.goal=goal; this.guide=guide; }
        @Override public String toString() { return title; }
    }

    public record Entry(boolean directory, int mode, String owner, String content) {
        public String permissions() {
            var bits = new StringBuilder(directory ? "d" : "-");
            for (int i=8;i>=0;i--) bits.append((mode & (1<<i))==0 ? '-' : "rwx".charAt(2-i%3));
            return bits.toString();
        }
        public boolean allows(int mask) {
            int rights = owner.equals("student") ? mode>>6 : mode;
            return (rights & mask)==mask;
        }
        String describe() { return permissions()+"  "+owner+"  "+owner; }
    }
    public record Job(int pid,int parent,String name,int cpu,int memory) {}
    public record State(String cwd, Map<String,Entry> files, Map<String,String> env, Map<Integer,Job> jobs,
                        int nextPid, List<String> journal) {
        public State {
            files = Collections.unmodifiableMap(new TreeMap<>(files));
            env = Collections.unmodifiableMap(new TreeMap<>(env));
            jobs = Collections.unmodifiableMap(new TreeMap<>(jobs));
            journal = List.copyOf(journal);
        }
        public boolean active() { return jobs.values().stream().anyMatch(j -> j.name().equals("web")); }
        public String status() { return "web: "+(active() ? "active" : "inactive")+"\n"; }
    }
    public record Result(String output, List<String> trace, boolean error) {}
    private final Mode mode;
    private State state;
    private final Deque<State> history = new ArrayDeque<>();
    public LinuxSandbox(Mode mode) {
        this.mode = mode;
        reset();
    }
    public State state() { return state; }
    public boolean canUndo() { return !history.isEmpty(); }
    public void reset() {
        var files = new TreeMap<String,Entry>();
        files.put(ROOT,dir());
        files.put(ROOT+"/src",dir());
        files.put(ROOT+"/README.md",file("Welcome to Linux\n"));
        files.put(ROOT+"/.env",file("STAGE=dev\n"));
        files.put(ROOT+"/app.log",file(LOG));
        files.put(ROOT+"/secret.txt",new Entry(false,0400,"student","Private notes\n"));
        var jobs = new TreeMap<Integer,Job>();
        jobs.put(1,new Job(1,0,"init",0,8));
        jobs.put(100,new Job(100,1,"shell",1,12));
        jobs.put(203,new Job(203,100,"worker",85,96));
        if (mode!=Mode.WEB && mode!=Mode.REPORT) jobs.put(204,new Job(204,1,"web",3,32));
        state = new State(ROOT,files,Map.of("HOME",ROOT,"PATH","/usr/bin:/bin","USER","student"),jobs,205,
                List.of(jobs.containsKey(204) ? "web started" : "web stopped for maintenance"));
        history.clear();
    }

    private static Entry dir() { return new Entry(true,0755,"student",""); }
    private static Entry file(String content) { return new Entry(false,0644,"student",content); }
    private boolean has(String name,String value) {
        var entry = state.files().get(ROOT+"/"+name);
        return entry!=null && !entry.directory() && entry.content().equals(value);
    }
    public boolean solved() {
        return switch (mode) {
            case FREE -> false;
            case FILES -> state.cwd().equals(ROOT+"/docs") && has("README.md","Welcome to Linux\n")
                    && has("docs/start.md","Welcome to Linux\n");
            case ACCESS -> new Entry(false,0600,"student","Private notes\n").equals(state.files().get(ROOT+"/secret.txt"));
            case STREAMS -> has("errors.txt","ERROR timeout\nERROR offline\n") && has("app.log",LOG);
            case SHELL -> "test".equals(state.env().get("STAGE")) && has("stage.txt","test\n");
            case JOBS -> !state.jobs().containsKey(203) && state.jobs().containsKey(204);
            case WEB -> state.active() && has("status.txt",state.status());
            case REPORT -> state.active() && !state.jobs().containsKey(203) && has("reports/count.txt","2\n")
                    && has("reports/web.txt",state.status()) && has("app.log",LOG);
        };
    }

    public Result run(String line) {
        var trace = new ArrayList<String>();
        try {
            require(line.length()<=300 && !line.matches("(?s).*\\p{Cntrl}.*"),"Use one line of up to 300 characters.");
            if (line.strip().equals("undo")) {
                require(canUndo(),"Nothing to undo.");
                state = history.pop();
                return new Result("Previous state restored.",List.of(),false);
            }
            var shell = new Shell(state);
            String output = shell.pipeline(line.strip(),trace);
            State next = shell.snapshot();
            if (!state.equals(next)) {
                history.push(state);
                if (history.size()>50) history.removeLast();
                state=next;
            }
            return new Result(output,List.copyOf(trace),false);
        } catch (IllegalArgumentException bad) {
            return new Result(bad.getMessage(),List.copyOf(trace),true);
        }
    }
    private static void require(boolean ok,String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }

    /** Command-local copy: a failed stage never partially updates the learning session. */
    private static final class Shell {
        private String cwd;
        private final TreeMap<String,Entry> files;
        private final TreeMap<String,String> env;
        private final TreeMap<Integer,Job> jobs;
        private final ArrayList<String> journal;
        private int nextPid;
        Shell(State state) {
            cwd=state.cwd(); files=new TreeMap<>(state.files()); env=new TreeMap<>(state.env());
            jobs=new TreeMap<>(state.jobs()); journal=new ArrayList<>(state.journal()); nextPid=state.nextPid();
        }
        State snapshot() { return new State(cwd,files,env,jobs,nextPid,journal); }
        private String expand(String token) {
            if (token.startsWith("'")) return token.substring(1,token.length()-1);
            if (token.startsWith("\"")) token=token.substring(1,token.length()-1);
            var vars = Pattern.compile("\\$([A-Za-z_][A-Za-z0-9_]*)").matcher(token);
            String value = vars.replaceAll(m -> java.util.regex.Matcher.quoteReplacement(
                    m.group(1).equals("PWD") ? cwd : env.getOrDefault(m.group(1),"")));
            require(value.length()<=512,"Expanded argument is too long.");
            return value;
        }
        String pipeline(String line,List<String> trace) {
            var matcher = TOKEN.matcher(line);
            var tokens = new ArrayList<String>();
            int end=0;
            while (matcher.find()) { tokens.add(matcher.group(1)); end=matcher.end(); }
            require(end==line.length() && !tokens.isEmpty(),"Unsupported syntax. Use Commands for examples.");
            var stages = new ArrayList<List<String>>();
            var words = new ArrayList<String>();
            String input="",target=null,operator="";
            for (int i=0;i<tokens.size();i++) {
                String t=tokens.get(i);
                if (t.equals("|")) {
                    require(!words.isEmpty() && stages.size()<7,"Use up to eight nonempty stages.");
                    stages.add(words);
                    words=new ArrayList<>();
                } else if (t.equals("<")) {
                    require(stages.isEmpty() && ++i<tokens.size(),"Use < file in the first stage.");
                    input=read(path(expand(tokens.get(i))));
                    trace.add("stdin ← "+tokens.get(i)+"\n"+input);
                } else if (t.endsWith(">")) {
                    require(i+2==tokens.size(),"End with one output file.");
                    operator=t;
                    target=path(expand(tokens.get(++i)));
                } else words.add(expand(t));
            }
            require(!words.isEmpty(),"Missing command.");
            stages.add(words);
            if (stages.size()>1 || operator.equals("2>")) {
                for (var stage : stages) require(Set.of("cat","grep","sort","wc","echo","ls","pwd","ps","printenv","journalctl").contains(stage.getFirst()),
                        "Pipes and 2> accept read-only commands.");
            }
            for (var stage : stages) {
                try {
                    input=execute(stage,input);
                    require(input.length()<=MAX_TEXT,"Output limit reached.");
                    trace.add(String.join(" ",stage)+" → stdout\n"+input);
                } catch (IllegalArgumentException error) {
                    trace.add("stderr → "+error.getMessage());
                    if (!operator.equals("2>")) throw error;
                    write(target,error.getMessage()+"\n",false);
                    trace.add("stderr → "+target);
                    return "";
                }
            }
            if (target!=null) {
                write(target,operator.equals("2>") ? "" : input,operator.equals(">>"));
                trace.add(operator+" "+target);
                if (!operator.equals("2>")) return "";
            }
            return input;
        }

        private String path(String raw) {
            require(!raw.isEmpty(),"Missing path.");
            boolean absolute=raw.startsWith("/");
            require(!absolute || raw.equals(ROOT) || raw.startsWith(ROOT+"/"),"Outside the virtual project.");
            String result=absolute ? ROOT : cwd;
            for (String part : (absolute ? raw.substring(ROOT.length()) : raw).split("/")) {
                if (part.isEmpty()) continue;
                var parent=entry(result);
                require(parent.directory() && parent.allows(1),"Cannot traverse "+result);
                if (part.equals(".")) continue;
                if (part.equals("..")) {
                    require(!result.equals(ROOT),"Outside the virtual project.");
                    result=parent(result);
                } else {
                    require(part.matches("[A-Za-z0-9_.-]{1,40}"),"Use simple file names.");
                    result+="/"+part;
                }
            }
            require(result.length()<=240,"Path too long.");
            return result;
        }
        static String parent(String path) { return path.substring(0,path.lastIndexOf('/')); }
        private Entry entry(String path) {
            var value=files.get(path);
            require(value!=null,"No such file or directory: "+path);
            return value;
        }
        private String read(String path) {
            var f=entry(path);
            require(!f.directory() && f.allows(4),"Cannot read file: "+path);
            return f.content();
        }
        private void writableParent(String path) {
            require(!path.equals(ROOT) && entry(parent(path)).allows(3),"Parent directory is protected.");
        }
        private void write(String path,String text,boolean append) {
            var old=files.get(path);
            if (old==null) {
                writableParent(path);
                require(files.size()<100,"100 entries reached.");
                old=file("");
            }
            require(!old.directory() && old.allows(2),"Cannot write file: "+path);
            String value=append ? old.content()+text : text;
            require(value.length()<=MAX_TEXT,"File limit reached.");
            files.put(path,new Entry(false,old.mode(),old.owner(),value));
        }
        private String execute(List<String> words,String input) {
            String command=words.getFirst();
            var a=words.subList(1,words.size());
            int n=a.size();
            String last=words.getLast();
            switch (command) {
                case "pwd" -> { if (n==0) return cwd+"\n"; }
                case "cd" -> {
                    if (n<=1) {
                        String p=n==0 ? ROOT : path(last);
                        require(entry(p).directory() && entry(p).allows(1),"Cannot enter directory.");
                        cwd=p;
                        return "";
                    }
                }
                case "ls" -> {
                    String flag=n>0 && a.getFirst().startsWith("-") ? a.getFirst() : "";
                    require(Set.of("","-a","-l","-la","-al").contains(flag) && n<=(flag.isEmpty()?1:2),"Use ls [-la] [directory].");
                    String p=n>(flag.isEmpty()?0:1) ? path(last) : cwd;
                    require(entry(p).directory() && entry(p).allows(5),"Cannot list directory.");
                    var out=new StringBuilder();
                    files.forEach((name,f) -> {
                        if (!parent(name).equals(p)) return;
                        String base=name.substring(p.length()+1);
                        if (base.startsWith(".") && !flag.contains("a")) return;
                        if (flag.contains("l")) out.append(f.describe()).append("  ");
                        out.append(base).append(f.directory()?"/\n":"\n");
                    });
                    return out.toString();
                }
                case "touch","mkdir","rm","rmdir" -> {
                    if (n!=1) break;
                    String p=path(last);
                    if (command.equals("touch")) write(p,"",true);
                    else if (command.equals("mkdir")) {
                        writableParent(p);
                        require(!files.containsKey(p) && files.size()<100,"Already exists or entry limit reached.");
                        files.put(p,dir());
                    } else {
                        writableParent(p);
                        require(entry(p).directory()==command.equals("rmdir"),"Use rm for files and rmdir for directories.");
                        require(!p.equals(cwd) && files.keySet().stream().noneMatch(k -> k.startsWith(p+"/")),"Directory in use or not empty.");
                        files.remove(p);
                    }
                    return "";
                }
                case "cp","mv" -> {
                    if (n!=2) break;
                    String from=path(a.getFirst()), to=path(last);
                    var source=entry(from);
                    if (files.containsKey(to) && entry(to).directory()) to=path(to+from.substring(from.lastIndexOf('/')));
                    require(!from.equals(to) && !source.directory(),"Choose a file and a different destination.");
                    if (command.equals("mv")) {
                        writableParent(from);
                        writableParent(to);
                        require(!files.containsKey(to) || !entry(to).directory(),"Destination is a directory.");
                        files.put(to,files.remove(from));
                    } else {
                        boolean fresh=!files.containsKey(to);
                        write(to,read(from),false);
                        if (fresh) files.put(to,new Entry(false,source.mode(),"student",source.content()));
                    }
                    return "";
                }
                case "chmod","sudo" -> {
                    boolean owner=command.equals("sudo");
                    if (owner ? n!=3 || !a.getFirst().equals("chown") : n!=2) break;
                    String p=path(last);
                    var f=entry(p);
                    String value=a.get(n-2);
                    if (owner) {
                        require(Set.of("root","student").contains(value),"Use student or root.");
                        files.put(p,new Entry(f.directory(),f.mode(),value,f.content()));
                    } else {
                        require(f.owner().equals("student") && value.matches("[0-7]{3}"),"Only the owner may set a three-digit octal mode.");
                        files.put(p,new Entry(f.directory(),Integer.parseInt(value,8),f.owner(),f.content()));
                    }
                    return "";
                }
                case "echo" -> { return String.join(" ",a)+"\n"; }
                case "cat","sort","wc","grep" -> {
                    int offset=command.equals("grep") || command.equals("wc") ? 1 : 0;
                    if (n<offset || n>offset+1 || command.equals("wc") && !a.getFirst().equals("-l")) break;
                    String data=n>offset ? read(path(last)) : input;
                    if (command.equals("cat")) return data;
                    if (command.equals("wc")) return data.chars().filter(c -> c=='\n').count()+"\n";
                    var lines=command.equals("sort") ? data.lines().sorted() : data.lines().filter(s -> s.contains(a.getFirst()));
                    return lines.map(s -> s+"\n").collect(Collectors.joining());
                }
                case "export" -> {
                    if (n!=1 || !last.matches("[A-Za-z_][A-Za-z0-9_]*=.*")) break;
                    int split=last.indexOf('=');
                    String key=last.substring(0,split);
                    require(!Set.of("PWD","HOME","USER").contains(key) && (env.containsKey(key) || env.size()<32),"Reserved variable or environment full.");
                    env.put(key,last.substring(split+1));
                    return "";
                }
                case "printenv" -> {
                    if (n==0) return env.entrySet().stream().map(e -> e+"\n").collect(Collectors.joining());
                    if (n==1) return (last.equals("PWD") ? cwd : env.getOrDefault(last,""))+"\n";
                }
                case "ps" -> {
                    if (n!=0) break;
                    var result=new StringBuilder("PID PPID CPU% MiB NAME\n");
                    jobs.values().forEach(j -> result.append(j.pid()+" "+j.parent()+" "+j.cpu()+" "+j.memory()+" "+j.name()+"\n"));
                    return result.toString();
                }
                case "kill" -> {
                    if (n!=1 || !last.matches("[0-9]{1,8}")) break;
                    int pid=Integer.parseInt(last);
                    require(pid>100 && jobs.containsKey(pid),"Protected or unknown PID.");
                    if (jobs.remove(pid).name().equals("web")) log("web terminated");
                    return "";
                }
                case "journalctl" -> { if (a.equals(List.of("-u","web"))) return String.join("\n",journal)+"\n"; }
                case "systemctl" -> {
                    if (n!=2 || !last.equals("web")) break;
                    String action=a.getFirst();
                    if (action.equals("status")) return snapshot().status();
                    require(Set.of("stop","start","restart").contains(action),"Use status, start, stop or restart.");
                    if (!action.equals("start") && jobs.values().removeIf(j -> j.name().equals("web"))) log("web stopped");
                    if (!action.equals("stop") && !snapshot().active()) {
                        jobs.put(nextPid,new Job(nextPid,1,"web",3,32));
                        nextPid++;
                        log("web started");
                    }
                    return "";
                }
            }
            throw new IllegalArgumentException("Unsupported command or arguments. See Commands.");
        }
        private void log(String event) {
            journal.add(event);
            if (journal.size()>32) journal.removeFirst();
        }
    }
}
