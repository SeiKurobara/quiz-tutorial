package com.devlearn.practice;

import java.util.*;
import java.util.stream.Collectors;
import java.util.regex.Pattern;

/** Small, in-memory Git model. Files are single lines, commits store complete snapshots. */
public final class GitSandbox {
    public record Commit(int id, String message, List<Integer> parents, Map<String,String> files) {
        public Commit {
            parents = List.copyOf(parents);
            files = Map.copyOf(files);
        }
        public String label() { return "C" + id; }
    }

    public record State(List<Commit> commits, Map<String,Integer> branches, String branch,
                        Map<String,String> index, Map<String,String> work) {
        public State {
            commits = List.copyOf(commits);
            branches = Map.copyOf(branches);
            index = Map.copyOf(index);
            work = Map.copyOf(work);
        }
        public Commit head() { return commits.get(branches.get(branch)); }
        public List<String> refs(int id) {
            return branches.keySet().stream().filter(b -> branches.get(b) == id).sorted()
                    .map(b -> b.equals(branch) ? "HEAD → " + b : b).toList();
        }
        public String inspect(int id) {
            var c = commits.get(id);
            var parents = c.parents().stream().map(i -> "C" + i).collect(Collectors.joining(", "));
            var before = c.parents().isEmpty() ? Map.<String,String>of() : commits.get(c.parents().getFirst()).files();
            return c.label() + "  ·  " + c.message() + "\nParents: " + (parents.isEmpty() ? "none" : parents)
                    + "\n" + diff(before, c.files());
        }
        public String status() {
            return "On " + branch + " · " + head().label() + "\nStaged: " + changes(head().files(), index)
                    + "\nNot staged: " + changes(index, tracked())
                    + (index.keySet().equals(work.keySet()) ? "" : "\nUntracked: " + work.keySet().stream()
                    .filter(k -> !index.containsKey(k)).sorted().collect(Collectors.joining(", ")));
        }
        private Map<String,String> tracked() {
            var tracked = new HashMap<>(work);
            tracked.keySet().retainAll(index.keySet());
            return tracked;
        }
        private Set<Integer> ancestors(int tip) {
            var ids = new TreeSet<Integer>(Comparator.reverseOrder());
            var pending = new ArrayDeque<Integer>();
            pending.add(tip);
            while (!pending.isEmpty()) {
                int id = pending.pop();
                if (ids.add(id)) pending.addAll(commits.get(id).parents());
            }
            return ids;
        }
    }

    public enum Mode {
        SANDBOX("Sandbox", "Explore the fork. Select a commit to inspect its changes, or merge docs into main.",
                "git merge docs"),
        SNAPSHOT("1 · Stage and commit", "Commit the pending README.md edit on main. Leave notes.txt unstaged and unchanged.",
                "git add README.md\ngit commit -m \"Document setup\""),
        BRANCH("2 · Branch", "Create feature, commit the pending README.md edit there, then switch back to main at C0.",
                "git switch -c feature\ngit add README.md\ngit commit -m \"Add guide\"\ngit switch main"),
        MERGE("3 · Merge", "On main, integrate docs with a two-parent merge. Keep both edits and the docs pointer.",
                "git switch main\ngit merge docs");

        private final String title;
        public final String goal, hint;
        Mode(String title, String goal, String hint) { this.title = title; this.goal = goal; this.hint = hint; }
        @Override public String toString() { return title; }
    }

    private static final String README = "README.md";
    private static final Map<String,String> BASE = Map.of(README, "Project");
    private static final Map<String,String> GUIDE = Map.of(README, "Project setup guide");
    private static final int LIMIT = 100;
    private static final Pattern MESSAGE = Pattern.compile(
            "[ \\t]*git[ \\t]+commit[ \\t]+-m[ \\t]+(?:\"([^\"\\p{Cntrl}]*)\"|'([^'\\p{Cntrl}]*)')[ \\t]*");
    private final Mode mode;
    private final Deque<State> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private State state;

    public GitSandbox(Mode mode) {
        this.mode = mode;
        reset();
    }
    public State state() { return state; }
    public boolean canUndo() { return !undo.isEmpty(); }
    public boolean canRedo() { return !redo.isEmpty(); }

    private void reset() {
        var root = new Commit(0, "Start project", List.of(), BASE);
        if (mode == Mode.SANDBOX || mode == Mode.MERGE) {
            var files = Map.of(README, "Project", "app.txt", "Welcome");
            var docs = new Commit(1, "Document setup", List.of(0), GUIDE);
            var main = new Commit(2, "Add welcome screen", List.of(0), files);
            state = new State(List.of(root, docs, main), Map.of("main",2,"docs",1), "main", files, files);
        } else {
            var work = mode == Mode.SNAPSHOT ? with(GUIDE, "notes.txt", "Draft") : GUIDE;
            state = new State(List.of(root), Map.of("main",0), "main", BASE, work);
        }
        undo.clear();
        redo.clear();
    }

    public boolean solved() {
        if (!state.branch().equals("main") || !state.index().equals(state.head().files())) return false;
        return switch (mode) {
            case SANDBOX -> false;
            case SNAPSHOT -> state.head().files().equals(GUIDE) && state.work().equals(with(GUIDE,"notes.txt","Draft"));
            case BRANCH -> state.head().id() == 0 && state.work().equals(BASE) && state.branches().containsKey("feature")
                    && state.commits().get(state.branches().get("feature")).files().equals(GUIDE);
            case MERGE -> state.branches().get("docs") == 1 && state.head().parents().equals(List.of(2,1))
                    && state.head().files().equals(with(GUIDE,"app.txt","Welcome")) && state.work().equals(state.index());
        };
    }

    public String run(String line) {
        try {
            if (line.length() > 300) return "Error: limit commands to 300 characters.";
            var message = MESSAGE.matcher(line);
            var cmd = message.matches() ? new Command("git", List.of("commit", "-m",
                    message.group(1) == null ? message.group(2) : message.group(1))) : Command.parse(line);
            if (cmd.args().isEmpty()) {
                switch (cmd.name()) {
                    case "reset" -> { reset(); return "Restored the starting repository."; }
                    case "undo" -> { return move(undo,redo,"undo"); }
                    case "redo" -> { return move(redo,undo,"redo"); }
                    case "help" -> { return HELP; }
                }
            }
            var before = state;
            String reply = execute(cmd);
            if (!before.equals(state)) {
                undo.push(before);
                if (undo.size() > LIMIT) undo.removeLast();
                redo.clear();
            }
            return reply;
        } catch (IllegalArgumentException bad) {
            return "Error: " + bad.getMessage();
        }
    }

    public static final String HELP = """
            Simulation only · one command at a time
            edit README.md "New text"  (lab command: replace one line)
            git status  ·  git diff  ·  git diff --staged
            git add README.md  ·  git add .
            git commit -m "Update docs"
            git branch  ·  git branch feature
            git switch feature  ·  git switch -c topic
            git merge docs  ·  git log --oneline  ·  git show C0
            undo  ·  redo  ·  reset  (current scenario only)
            Use simple names and quoted messages. Merge conflicts stop before changing files.""";

    private String move(Deque<State> from, Deque<State> to, String name) {
        if (from.isEmpty()) return "Nothing to " + name + ".";
        to.push(state);
        state = from.pop();
        return name + " · " + state.status();
    }

    private String execute(Command cmd) {
        var args = cmd.args();
        if (cmd.name().equals("edit") && args.size() == 2) {
            String path = args.getFirst();
            require(path.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,39}"), "Use a simple file name, such as README.md.");
            state = new State(state.commits(),state.branches(),state.branch(),state.index(),with(state.work(),path,args.getLast()));
            return "Edited " + path + " in the working tree. Stage it with git add " + path;
        }
        require(cmd.name().equals("git") && !args.isEmpty(), "Type help for supported commands.");
        var rest = args.subList(1,args.size());
        String last = args.getLast();
        switch (args.getFirst()) {
            case "status" -> { if (rest.isEmpty()) return state.status(); }
            case "log" -> {
                if (rest.isEmpty() || rest.equals(List.of("--oneline")))
                    return state.ancestors(state.head().id()).stream().map(state.commits()::get)
                            .map(c -> c.label() + " " + c.message()).collect(Collectors.joining("\n"));
            }
            case "show" -> {
                if (rest.isEmpty() || rest.equals(List.of("HEAD"))) return state.inspect(state.head().id());
                if (rest.size() == 1 && last.matches("C[0-9]{1,3}")) {
                    int id = Integer.parseInt(last.substring(1));
                    require(id < state.commits().size(),"Unknown commit.");
                    return state.inspect(id);
                }
            }
            case "diff" -> {
                if (rest.isEmpty()) return diff(state.index(),state.tracked());
                if (rest.equals(List.of("--staged"))) return diff(state.head().files(),state.index());
            }
            case "add" -> {
                if (rest.size() == 1) {
                    require(last.equals(".") || state.work().containsKey(last),"Unknown file. Try git status.");
                    var staged = last.equals(".") ? state.work() : with(state.index(),last,state.work().get(last));
                    state = new State(state.commits(),state.branches(),state.branch(),staged,state.work());
                    return state.status();
                }
            }
            case "commit" -> {
                if (rest.size() == 2 && rest.getFirst().equals("-m")) {
                    require(!last.isBlank(),"Enter a message.");
                    require(!state.index().equals(state.head().files()),"Nothing staged. Edit a file, then use git add.");
                    return commit(last, List.of(state.head().id()), state.index(),state.work());
                }
            }
            case "branch" -> {
                if (rest.isEmpty()) return state.branches().keySet().stream().sorted()
                        .map(b -> (b.equals(state.branch()) ? "* " : "  ") + b + " → C" + state.branches().get(b))
                        .collect(Collectors.joining("\n"));
                if (rest.size() == 1) return create(last,false);
            }
            case "switch" -> {
                if (rest.size() == 2 && rest.getFirst().equals("-c")) return create(last,true);
                if (rest.size() == 1) {
                    int tip = tip(last);
                    if (tip != state.head().id()) clean();
                    var files = state.commits().get(tip).files();
                    state = tip == state.head().id()
                            ? new State(state.commits(),state.branches(),last,state.index(),state.work())
                            : new State(state.commits(),state.branches(),last,files,files);
                    return "HEAD → " + last + " at C" + tip;
                }
            }
            case "merge" -> { if (rest.size() == 1) return merge(last); }
        }
        throw new IllegalArgumentException("Unsupported arguments. Type help for examples.");
    }

    private String create(String name, boolean checkout) {
        require(name.matches("[A-Za-z0-9_][A-Za-z0-9_-]{0,23}(/[A-Za-z0-9_-]+)*") && name.length() <= 32
                && !name.equals("HEAD"),"Use a short branch name such as feature/login.");
        require(state.branches().size() < 8, "This lab supports up to eight branches.");
        require(state.branches().keySet().stream().noneMatch(b -> b.equals(name) || b.startsWith(name+"/") || name.startsWith(b+"/")),
                "Branch name already in use.");
        state = new State(state.commits(),with(state.branches(),name,state.head().id()),
                checkout ? name : state.branch(),state.index(),state.work());
        return "Created " + name + " at " + state.head().label() + ". HEAD → " + state.branch();
    }

    private int tip(String name) {
        require(state.branches().containsKey(name),"Unknown branch. Try git branch.");
        return state.branches().get(name);
    }

    private void clean() {
        require(state.work().equals(state.index()) && state.index().equals(state.head().files()),
                "This lab requires a clean working tree here. Commit your changes or undo the edit.");
    }

    private String merge(String name) {
        int theirs = tip(name), ours = state.head().id();
        var ancestors = state.ancestors(ours);
        if (ancestors.contains(theirs)) return "Already up to date.";
        clean();
        var incoming = state.commits().get(theirs).files();
        var other = state.ancestors(theirs);
        if (other.contains(ours)) {
            state = new State(state.commits(),with(state.branches(),state.branch(),theirs),state.branch(),incoming,incoming);
            return "Fast-forward: moved " + state.branch() + " to C" + theirs + " without a new commit.";
        }
        ancestors.retainAll(other);
        int baseId = ancestors.iterator().next();
        require(state.ancestors(baseId).containsAll(ancestors),"Multiple merge bases are outside this lab.");
        var base = state.commits().get(baseId).files();
        var merged = new TreeMap<>(state.work());
        for (var file : incoming.entrySet()) {
            String old = base.get(file.getKey()), current = merged.get(file.getKey());
            if (file.getValue().equals(old)) continue;
            require(Objects.equals(current, old) || file.getValue().equals(current),
                    "Conflict in " + file.getKey() + ". Merge stopped; no changes applied.");
            merged.put(file.getKey(),file.getValue());
        }
        return commit("Merge " + name + " into " + state.branch(),List.of(ours,theirs),merged,merged);
    }

    private String commit(String message, List<Integer> parents, Map<String,String> files, Map<String,String> work) {
        var commits = new ArrayList<>(state.commits());
        require(commits.size() < LIMIT, "100 commits reached. Reset to start over.");
        var next = new Commit(commits.size(),message,parents,files);
        commits.add(next);
        state = new State(commits,with(state.branches(),state.branch(),next.id()),state.branch(),files,work);
        return "[" + state.branch() + " " + next.label() + "] " + message;
    }

    private static void require(boolean valid, String reason) {
        if (!valid) throw new IllegalArgumentException(reason);
    }

    private static <T> Map<String,T> with(Map<String,T> map, String key, T value) {
        var copy = new HashMap<>(map);
        copy.put(key,value);
        return copy;
    }

    private static String changes(Map<String,String> old, Map<String,String> files) {
        return old.equals(files) ? "none" : files.keySet().stream().sorted()
                .filter(k -> !files.get(k).equals(old.get(k))).collect(Collectors.joining(", "));
    }

    private static String diff(Map<String,String> old, Map<String,String> files) {
        return old.equals(files) ? "No file changes." : files.keySet().stream().sorted()
                .filter(k -> !files.get(k).equals(old.get(k)))
                .map(k -> k + "\n" + (old.containsKey(k) ? "− " + old.get(k) + "\n" : "") + "+ " + files.get(k))
                .collect(Collectors.joining("\n"));
    }
}
