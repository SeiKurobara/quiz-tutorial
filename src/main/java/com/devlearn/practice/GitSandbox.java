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

    public record Conflict(String base, String ours, String theirs) {
        public String markers() {
            return "<<<<<<< HEAD\n" + Objects.toString(ours,"(deleted)") + "\n=======\n"
                    + Objects.toString(theirs,"(deleted)") + "\n>>>>>>> incoming";
        }
    }

    public record Pending(String name, int tip, Map<String,Conflict> conflicts, Set<String> unresolved) {
        public Pending {
            conflicts = Map.copyOf(conflicts);
            unresolved = Set.copyOf(unresolved);
        }
    }

    public record State(List<Commit> commits, Map<String,Integer> branches, String branch,
                        Map<String,String> index, Map<String,String> work, List<Integer> reflog,
                        GitRemote remote, Pending pending) {
        public State {
            commits = List.copyOf(commits);
            branches = Map.copyOf(branches);
            index = Map.copyOf(index);
            work = Map.copyOf(work);
            reflog = List.copyOf(reflog);
            if (!branch.isEmpty() && !reflog.getFirst().equals(branches.get(branch)))
                throw new IllegalArgumentException("HEAD must match the current branch.");
        }
        public boolean detached() { return branch.isEmpty(); }
        public String position() { return detached() ? "HEAD detached" : "HEAD → " + branch; }
        public Commit head() { return commits.get(reflog.getFirst()); }
        private State files(Map<String,String> staged, Map<String,String> working) {
            return new State(commits,branches,branch,staged,working,reflog,remote,pending);
        }
        private State mergeState(Pending merge) {
            return new State(commits,branches,branch,index,work,reflog,remote,merge);
        }
        State sync(List<Commit> history, GitRemote origin) {
            return new State(history,branches,branch,index,work,reflog,origin,pending);
        }
        private State at(List<Commit> history, Map<String,Integer> refs, String name, int id,
                         Map<String,String> staged, Map<String,String> working) {
            var log = new ArrayList<>(reflog);
            if (id != head().id() || !name.equals(branch)) log.addFirst(id);
            if (log.size() > LIMIT) log.removeLast();
            return new State(history,refs,name,staged,working,log,remote,pending);
        }
        private State moveHead(List<Commit> history, int id, Map<String,String> staged, Map<String,String> working) {
            return at(history,detached() ? branches : with(branches,branch,id),branch,id,staged,working);
        }
        public String logEntries() {
            var out = new StringBuilder();
            for (int i = 0; i < reflog.size(); i++) {
                var c = commits.get(reflog.get(i));
                out.append("HEAD@{").append(i).append("}  ").append(c.label()).append("  ").append(c.message()).append('\n');
            }
            return out.toString();
        }
        public List<String> refs(int id) {
            var labels = new ArrayList<String>();
            if (detached() && id == head().id()) labels.add(position());
            branches.keySet().stream().filter(b -> branches.get(b) == id).sorted()
                    .map(b -> b.equals(branch) ? position() : b).forEach(labels::add);
            remote.tracking().keySet().stream().filter(b -> remote.tracking().get(b)==id).sorted()
                    .map(b -> "origin/" + b).forEach(labels::add);
            return List.copyOf(labels);
        }
        public Set<Integer> reachable() {
            var live = ancestors(head().id());
            for (int tip : branches.values()) live.addAll(ancestors(tip));
            for (int tip : remote.tracking().values()) live.addAll(ancestors(tip));
            return live;
        }
        public String inspect(int id) {
            var c = commits.get(id);
            var parents = c.parents().stream().map(i -> "C" + i).collect(Collectors.joining(", "));
            var before = c.parents().isEmpty() ? Map.<String,String>of() : commits.get(c.parents().getFirst()).files();
            return c.label() + "  ·  " + c.message() + "\nParents: " + (parents.isEmpty() ? "none" : parents)
                    + "\n" + diff(before, c.files());
        }
        public String status() {
            return position() + " · " + head().label()
                    + (remote.tracking().containsKey(branch) ? "\n" + remote.distance(this) : "")
                    + (pending == null ? "" : "\nMerging " + pending.name() + " · " +
                    (pending.unresolved().isEmpty() ? "ready to continue" : "resolve: " + String.join(", ",pending.unresolved())))
                    + "\nStaged: " + changes(head().files(), index)
                    + "\nNot staged: " + changes(index, tracked())
                    + (index.keySet().containsAll(work.keySet()) ? "" : "\nUntracked: " + work.keySet().stream()
                    .filter(k -> !index.containsKey(k)).sorted().collect(Collectors.joining(", ")));
        }
        private Map<String,String> tracked() {
            var tracked = new HashMap<>(work);
            tracked.keySet().retainAll(index.keySet());
            return tracked;
        }
        Set<Integer> ancestors(int tip) {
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
                "git switch main\ngit merge docs"),
        RECOVER("4 · Recover", "The welcome screen was lost after a reset. Use the reflog to restore main to its original tip.",
                "git reflog\ngit reset --hard HEAD@{1}"),
        UNDO_COMMIT("5 · Uncommit", "Move main back to C0. Keep the welcome screen staged, ready to commit again.",
                "git reset --soft HEAD~1"),
        RESCUE("6 · Rescue", "HEAD is detached. Save the draft commit on a branch named rescue and return to main.",
                "git branch rescue\ngit switch main"),
        TRANSFER("7 · Transfer", "Move the welcome change from main to docs. Leave main at C0 and docs with both files.",
                "git switch docs\ngit cherry-pick C2\ngit switch main\ngit reset --hard C0"),
        REBASE("8 · Rebase", "Replay docs on main. Stay on docs with a single new commit above C2, preserving both files.",
                "git switch docs\ngit rebase main"),
        RESTORE("9 · Restore", "Discard the staged and working README edits without creating a commit.",
                "git restore --staged README.md\ngit restore README.md"),
        CONFLICT("10 · Resolve", "Merge docs into main. Resolve README.md with “Welcome guide”, stage it and finish the merge.",
                "git merge docs\nedit README.md \"Welcome guide\"\ngit add README.md\ngit merge --continue"),
        FETCH("11 · Fetch", "A teammate pushed a change. Update origin/main without moving local main or changing your files.",
                "git fetch origin"),
        PULL("12 · Pull", "Bring the teammate’s update into main with a fast-forward. Keep the shared history intact.",
                "git pull --ff-only origin main"),
        SYNC("13 · Reconcile", "Your teammate pushed first. Integrate both changes on main, then publish the combined history.",
                "git fetch origin\ngit merge origin/main\ngit push origin main"),
        REVIEW("14 · Pull request", "On feature, commit guide.txt containing Quick start. Publish, open, approve and merge a request. Sync local main.",
                "git switch -c feature\nedit guide.txt \"Quick start\"\ngit add guide.txt\ngit commit -m Guide\ngit push origin feature\npr open feature\npr approve\npr merge\ngit switch main\ngit pull --ff-only origin main"),
        HOTFIX("15 · Hotfix", "Rescue the detached draft as hotfix. Combine it with main, keeping both files and the setup guide. Publish main.",
                "git branch hotfix\ngit switch main\ngit merge hotfix\ngit push origin main");

        private final String title;
        public final String goal, hint;
        Mode(String title, String goal, String hint) { this.title = title; this.goal = goal; this.hint = hint; }
        @Override public String toString() { return title; }
    }

    private static final String README = "README.md";
    private static final Map<String,String> BASE = Map.of(README, "Project");
    private static final Map<String,String> GUIDE = Map.of(README, "Project setup guide");
    private static final Map<String,String> WELCOME = with(BASE,"app.txt","Welcome");
    private static final Map<String,String> BOTH = with(GUIDE,"app.txt","Welcome");
    static final int LIMIT = 100;
    private static final Pattern EDIT = Pattern.compile(
            "[ \\t]*(edit|peer)[ \\t]+([A-Za-z0-9][A-Za-z0-9._-]{0,39})[ \\t]+\"([^\"\\p{Cntrl}]*)\"[ \\t]*");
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
        if (mode != Mode.SNAPSHOT && mode != Mode.BRANCH) {
            var docs = new Commit(1, "Document setup", List.of(0), GUIDE);
            var main = new Commit(2, "Add welcome screen", List.of(0), WELCOME);
            var origin = GitRemote.at(2);
            state = new State(List.of(root, docs, main), Map.of("main",2,"docs",1), "main", WELCOME, WELCOME, List.of(2),origin,null);
            switch (mode) {
                case CONFLICT -> {
                    var local = with(WELCOME,README,"Welcome");
                    commit("Write welcome",List.of(2),local,local);
                }
                case FETCH, PULL, SYNC -> {
                    state = origin.peer(state,"team.txt","Team update");
                    if (mode == Mode.SYNC) {
                        var local = with(WELCOME,"local.txt","Local update");
                        commit("Add local note",List.of(2),local,local);
                    }
                }
                case RECOVER -> state = state.moveHead(state.commits(),0,BASE,BASE);
                case RESCUE, HOTFIX -> {
                    state = state.at(state.commits(),state.branches(),"",1,GUIDE,GUIDE);
                    var draft = with(GUIDE,"draft.txt","Draft");
                    commit("Save draft",List.of(1),draft,draft);
                }
                case RESTORE -> state = state.files(with(WELCOME,README,"Staged typo"),with(WELCOME,README,"Another typo"));
                default -> {}
            }
        } else {
            var work = mode == Mode.SNAPSHOT ? with(GUIDE, "notes.txt", "Draft") : GUIDE;
            state = new State(List.of(root), Map.of("main",0), "main", BASE, work, List.of(0),GitRemote.at(0),null);
        }
        undo.clear();
        redo.clear();
    }

    public boolean solved() {
        if (state.pending() != null) return false;
        if (!state.branch().equals(mode == Mode.REBASE ? "docs" : "main")) return false;
        if (mode == Mode.UNDO_COMMIT) return state.head().id() == 0 && state.index().equals(WELCOME) && state.work().equals(WELCOME);
        if (!state.index().equals(state.head().files())) return false;
        if (mode != Mode.SNAPSHOT && !state.work().equals(state.index())) return false;
        return switch (mode) {
            case SANDBOX, UNDO_COMMIT -> false;
            case SNAPSHOT -> state.head().files().equals(GUIDE) && state.work().equals(with(GUIDE,"notes.txt","Draft"));
            case BRANCH -> state.head().id() == 0 && state.work().equals(BASE) && state.branches().containsKey("feature")
                    && state.commits().get(state.branches().get("feature")).files().equals(GUIDE);
            case MERGE -> state.branches().get("docs") == 1 && state.head().parents().equals(List.of(2,1))
                    && state.head().files().equals(BOTH);
            case RECOVER -> state.head().id() == 2;
            case RESTORE -> state.head().id() == 2 && state.commits().size() == 3;
            case RESCUE -> state.head().id() == 2 && Objects.equals(state.branches().get("rescue"),3);
            case TRANSFER -> state.head().id() == 0 && state.commits().get(state.branches().get("docs")).files().equals(BOTH);
            case REBASE -> state.branches().get("main") == 2 && state.head().parents().equals(List.of(2))
                    && state.head().files().equals(BOTH);
            case CONFLICT -> state.head().parents().equals(List.of(3,1)) && state.work().equals(with(WELCOME,README,"Welcome guide"));
            case FETCH -> state.head().id() == 2 && state.remote().tracking().get("main") == 3;
            case PULL -> state.head().id() == 3 && state.remote().tracking().get("main") == 3;
            case SYNC -> state.remote().server().get("main") == state.head().id()
                    && state.ancestors(state.head().id()).contains(3)
                    && state.work().equals(with(with(WELCOME,"team.txt","Team update"),"local.txt","Local update"));
            case REVIEW -> {
                var review = state.remote().review();
                yield review != null && review.phase()==GitRemote.Phase.MERGED && review.branch().equals("feature")
                        && review.base()==2 && review.tip()==state.head().id()
                        && state.remote().server().get("main")==review.tip()
                        && Objects.equals(state.branches().get("feature"),review.tip())
                        && state.work().equals(with(WELCOME,"guide.txt","Quick start"));
            }
            case HOTFIX -> Objects.equals(state.branches().get("hotfix"),3)
                    && state.ancestors(state.head().id()).containsAll(List.of(2,3))
                    && state.remote().server().get("main")==state.head().id()
                    && state.work().equals(with(BOTH,"draft.txt","Draft"));
        };
    }

    public String run(String line) {
        return run(line, null);
    }

    /** The UI may supply a pick/drop editor. A cancelled plan makes no repository changes. */
    public String run(String line, java.util.function.UnaryOperator<List<Commit>> editor) {
        var before = state;
        try {
            if (line.length() > 300) return "Error: limit commands to 300 characters.";
            var message = MESSAGE.matcher(line);
            var edit = EDIT.matcher(line);
            var cmd = edit.matches() ? new Command(edit.group(1),List.of(edit.group(2),edit.group(3)))
                    : message.matches() ? new Command("git", List.of("commit", "-m",
                    message.group(1) == null ? message.group(2) : message.group(1))) : Command.parseGit(line);
            if (cmd.args().isEmpty()) {
                switch (cmd.name()) {
                    case "reset" -> { reset(); return "Restored the starting repository."; }
                    case "undo" -> { return move(undo,redo,"undo"); }
                    case "redo" -> { return move(redo,undo,"redo"); }
                    case "help" -> { return HELP; }
                }
            }
            String reply = execute(cmd, editor);
            if (!before.equals(state)) {
                undo.push(before);
                if (undo.size() > LIMIT) undo.removeLast();
                redo.clear();
            }
            return reply;
        } catch (IllegalArgumentException bad) {
            state = before;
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
            git rebase main  ·  git cherry-pick C1  ·  git revert HEAD
            git rebase -i main  (pick, drop or reorder linear commits)
            git reset --soft HEAD~1  (keep staging and edits)
            git reset --mixed C0  (keep edits only)
            git reset --hard C0  (replace tracked files)
            git restore --staged README.md  ·  git restore README.md
            git switch --detach C1  ·  git switch -c rescue
            git reflog  ·  git show HEAD@{1}  (previous HEAD)
            undo  ·  redo  ·  reset  (current scenario only)
            peer team.txt "New work"  (teammate pushes to the simulated server)
            git fetch origin  ·  git pull origin main  ·  git push origin main
            git branch -r  ·  git merge origin/main
            pr open feature  ·  pr approve  ·  pr merge
            Lab-only pull requests: publish a branch ahead of server main.
            Simulate approval and a server fast-forward, then pull locally.
            Resolve a merge with the editor or edit, then git add the file.
            git merge --continue  ·  git merge --abort""";

    private String move(Deque<State> from, Deque<State> to, String name) {
        if (from.isEmpty()) return "Nothing to " + name + ".";
        to.push(state);
        state = from.pop();
        return name + " · " + state.status();
    }

    private String execute(Command cmd, java.util.function.UnaryOperator<List<Commit>> editor) {
        var args = cmd.args();
        if (cmd.name().equals("pr")) {
            state = state.remote().request(state,args);
            var review = state.remote().review();
            return "Request " + review.phase() + " · " + review.branch() + " C" + review.tip()
                    + " → main at C" + review.base() + "\n" + diff(state.commits().get(review.base()).files(),
                    state.commits().get(review.tip()).files());
        }
        if ((cmd.name().equals("edit") || cmd.name().equals("peer")) && args.size() == 2) {
            String path = args.getFirst();
            require(path.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,39}"), "Use a simple file name, such as README.md.");
            if (cmd.name().equals("peer")) {
                state = state.remote().peer(state,path,args.getLast());
                return "Teammate pushed to main on the server. Fetch to refresh origin/main.";
            }
            require(state.pending()==null || state.pending().conflicts().containsKey(path),
                    "Finish or abort this merge before editing unrelated files.");
            state = state.files(state.index(),with(state.work(),path,args.getLast()));
            return "Edited " + path + " in the working tree. Stage it with git add " + path;
        }
        require(cmd.name().equals("git") && !args.isEmpty(), "Type help for supported commands.");
        var rest = args.subList(1,args.size());
        String last = args.getLast();
        if (state.pending() != null) {
            require(Set.of("status","log","show","diff","add","merge","checkout","commit","reflog").contains(args.getFirst()),
                    "Finish this merge or use git merge --abort.");
        }
        switch (args.getFirst()) {
            case "fetch" -> {
                if (rest.isEmpty() || rest.equals(List.of("origin"))) {
                    state = state.remote().fetch(state);
                    return "Fetched origin. HEAD and working files unchanged.\n" + state.remote().distance(state);
                }
            }
            case "push" -> {
                if (rest.isEmpty() || rest.size() == 2 && rest.getFirst().equals("origin")) {
                    String branch = rest.isEmpty() ? state.branch() : last;
                    state = state.remote().push(state,branch);
                    return "Published " + branch + " to simulated origin.";
                }
            }
            case "pull" -> {
                boolean ff = !rest.isEmpty() && rest.getFirst().equals("--ff-only");
                var from = ff ? rest.subList(1,rest.size()) : rest;
                require(from.isEmpty() || from.size()==2 && from.getFirst().equals("origin"),"Try git pull origin main.");
                String name = from.isEmpty() ? state.branch() : last;
                require(state.remote().server().containsKey(name),"No such remote branch.");
                clean();
                state = state.remote().fetch(state);
                int other = state.remote().tracking().get(name);
                if (ff && !state.ancestors(other).contains(state.head().id()) && !state.ancestors(state.head().id()).contains(other))
                    return "Fetched. Fast-forward refused: histories diverged. Merge origin/" + name + " or rebase.";
                return "Fetched. " + merge("origin/" + name);
            }
            case "checkout" -> {
                if (rest.size()==2 && Set.of("--ours","--theirs").contains(rest.getFirst())) {
                    require(state.pending()!=null && state.pending().unresolved().contains(last),"Choose an unresolved file.");
                    var conflict = state.pending().conflicts().get(last);
                    String value = rest.getFirst().equals("--ours") ? conflict.ours() : conflict.theirs();
                    var work = new TreeMap<>(state.work());
                    if (value == null) work.remove(last);
                    else work.put(last,value);
                    state = state.files(state.index(),work);
                    return "Selected " + rest.getFirst() + ". Stage with git add " + last;
                }
            }
            case "status" -> { if (rest.isEmpty()) return state.status(); }
            case "log" -> {
                if (rest.isEmpty() || rest.equals(List.of("--oneline")))
                    return state.ancestors(state.head().id()).stream().map(state.commits()::get)
                            .map(c -> c.label() + " " + c.message()).collect(Collectors.joining("\n"));
            }
            case "show" -> {
                if (rest.isEmpty() || rest.equals(List.of("HEAD"))) return state.inspect(state.head().id());
                if (rest.size() == 1) return state.inspect(resolve(last));
            }
            case "diff" -> {
                if (rest.isEmpty()) return diff(state.index(),state.tracked());
                if (rest.equals(List.of("--staged"))) return diff(state.head().files(),state.index());
            }
            case "add" -> {
                if (rest.size() == 1) return stage(last);
            }
            case "commit" -> {
                if (rest.size() == 2 && rest.getFirst().equals("-m")) {
                    require(!last.isBlank(),"Enter a message.");
                    if (state.pending()!=null) return finishMerge(last);
                    require(!state.index().equals(state.head().files()),"Nothing staged. Edit a file, then use git add.");
                    return commit(last, List.of(state.head().id()), state.index(),state.work());
                }
            }
            case "branch" -> {
                if (rest.equals(List.of("-r"))) return state.remote().tracking().keySet().stream().sorted()
                        .map(b -> "origin/" + b + " → C" + state.remote().tracking().get(b)).collect(Collectors.joining("\n"));
                if (rest.isEmpty()) return (state.detached() ? "* (HEAD detached at " + state.head().label() + ")\n" : "")
                        + state.branches().keySet().stream().sorted()
                        .map(b -> (b.equals(state.branch()) ? "* " : "  ") + b + " → C" + state.branches().get(b))
                        .collect(Collectors.joining("\n"));
                if (rest.size() == 1) return create(last,false,state.head().id());
                if (rest.size() == 2) return create(rest.getFirst(),false,resolve(last));
            }
            case "switch" -> {
                if (rest.size() == 2 && rest.getFirst().equals("-c")) return create(last,true,state.head().id());
                boolean detach = rest.size() == 2 && rest.getFirst().equals("--detach");
                if (rest.size() == 1 || detach) {
                    int tip = detach ? resolve(last) : tip(last);
                    if (tip != state.head().id()) clean();
                    var files = state.commits().get(tip).files();
                    boolean same = tip == state.head().id();
                    state = state.at(state.commits(),state.branches(),detach ? "" : last,tip,
                            same ? state.index() : files,same ? state.work() : files);
                    return state.position() + " at C" + tip;
                }
            }
            case "merge" -> {
                if (rest.equals(List.of("--continue"))) return finishMerge(null);
                if (rest.equals(List.of("--abort"))) {
                    require(state.pending()!=null,"No merge in progress.");
                    state = state.mergeState(null).files(state.head().files(),state.head().files());
                    return "Aborted. Restored the clean pre-merge files.";
                }
                if (rest.size() == 1) return merge(last);
            }
            case "reflog" -> { if (rest.isEmpty()) return state.logEntries(); }
            case "reset" -> {
                if (rest.isEmpty()) return resetTo("--mixed",state.head().id());
                if (rest.size() == 1 && last.startsWith("--")) return resetTo(last,state.head().id());
                if (rest.size() == 1 && !last.startsWith("-")) return resetTo("--mixed",resolve(last));
                if (rest.size() == 2) return resetTo(rest.getFirst(),resolve(last));
            }
            case "restore" -> {
                if (rest.size() == 1) return restore(last,false);
                if (rest.size() == 2 && rest.getFirst().equals("--staged")) return restore(last,true);
            }
            case "rebase" -> {
                if (rest.size() == 1) return rebase(resolve(last),null);
                if (rest.size() == 2 && rest.getFirst().equals("-i")) {
                    require(editor != null,"Open the interactive editor in Git Visual Lab.");
                    return rebase(resolve(last),editor);
                }
            }
            case "cherry-pick", "revert" -> {
                if (rest.size() == 1) {
                    clean();
                    return replay(state.commits().get(resolve(last)),args.getFirst().equals("revert"),false);
                }
            }
        }
        throw new IllegalArgumentException("Unsupported arguments. Type help for examples.");
    }

    private String create(String name, boolean checkout, int target) {
        require(name.matches("[A-Za-z0-9_][A-Za-z0-9_-]{0,23}(/[A-Za-z0-9_-]+)*") && name.length() <= 32
                && !name.startsWith("origin/") && !name.equals("HEAD") && !name.matches("C[0-9]+"),"Use a short branch name such as feature/login.");
        require(state.branches().size() < 8, "This lab supports up to eight branches.");
        require(state.branches().keySet().stream().noneMatch(b -> b.equals(name) || b.startsWith(name+"/") || name.startsWith(b+"/")),
                "Branch name already in use.");
        state = state.at(state.commits(),with(state.branches(),name,target),
                checkout ? name : state.branch(),state.head().id(),state.index(),state.work());
        return "Created " + name + " at C" + target + ". " + state.position();
    }

    private int tip(String name) {
        require(state.branches().containsKey(name),"Unknown branch. Try git branch.");
        return state.branches().get(name);
    }

    private int resolve(String ref) {
        if (ref.startsWith("origin/")) {
            Integer id = state.remote().tracking().get(ref.substring(7));
            require(id!=null,"Unknown tracking branch. Try git fetch origin.");
            return id;
        }
        if (ref.equals("HEAD")) return state.head().id();
        if (ref.matches("C[0-9]{1,3}")) {
            int id = Integer.parseInt(ref.substring(1));
            require(id < state.commits().size() && !state.remote().unfetched().contains(id),"Unknown local commit.");
            return id;
        }
        if (ref.matches("HEAD@\\{[0-9]{1,3}\\}")) {
            int i = Integer.parseInt(ref.substring(6,ref.length()-1));
            require(i < state.reflog().size(),"No such entry. Try git reflog.");
            return state.reflog().get(i);
        }
        if (ref.matches("HEAD~[0-9]{0,3}")) {
            int count = ref.length() == 5 ? 1 : Integer.parseInt(ref.substring(5));
            var c = state.head();
            while (count-- > 0) {
                require(!c.parents().isEmpty(),"No parent before the root commit.");
                c = state.commits().get(c.parents().getFirst());
            }
            return c.id();
        }
        return tip(ref);
    }

    private String resetTo(String option, int id) {
        var target = state.commits().get(id).files();
        var work = new TreeMap<>(state.work());
        switch (option) {
            case "--soft" -> state = state.moveHead(state.commits(),id,state.index(),work);
            case "--mixed" -> state = state.moveHead(state.commits(),id,target,work);
            case "--hard" -> {
                // Keep unrelated untracked paths, replace all tracked content.
                work.keySet().removeAll(state.index().keySet());
                work.putAll(target);
                state = state.moveHead(state.commits(),id,target,work);
            }
            default -> throw new IllegalArgumentException("Choose --soft, --mixed or --hard.");
        }
        return option + " · " + state.status();
    }

    private String restore(String path, boolean staged) {
        var source = staged ? state.head().files() : state.index();
        var destination = new TreeMap<>(staged ? state.index() : state.work());
        require(source.containsKey(path) || staged && destination.containsKey(path),"No tracked file at that path.");
        if (source.containsKey(path)) destination.put(path,source.get(path));
        else destination.remove(path);
        state = staged ? state.files(destination,state.work()) : state.files(state.index(),destination);
        return (staged ? "Updated index from HEAD. " : "Updated working file from index. ") + state.status();
    }

    /** Only linear topic commits are replayed. run() rolls back the entire batch on any conflict. */
    private String rebase(int onto, java.util.function.UnaryOperator<List<Commit>> editor) {
        clean();
        int original = state.head().id();
        boolean ancestor = state.ancestors(original).contains(onto);
        if (ancestor && editor == null) return "Already up to date.";
        var upstream = state.ancestors(onto);
        var todo = new ArrayList<Commit>();
        var cursor = state.head();
        while (!upstream.contains(cursor.id())) {
            require(cursor.parents().size() == 1,"Rebase needs a linear branch with a shared base.");
            todo.addFirst(cursor);
            cursor = state.commits().get(cursor.parents().getFirst());
        }
        List<Commit> picks = todo;
        if (editor != null && !todo.isEmpty()) {
            picks = editor.apply(List.copyOf(todo));
            if (picks == null) return "Rebase cancelled.";
            require(todo.containsAll(picks) && new HashSet<>(picks).size() == picks.size(),"Invalid replay plan.");
            if (ancestor && todo.equals(picks)) return "Already up to date.";
        }
        var files = state.commits().get(onto).files();
        state = state.moveHead(state.commits(),onto,files,files);
        var summary = new StringBuilder("Base: C" + onto);
        for (var source : picks) summary.append("\n").append(source.label()).append(" → ").append(replay(source,false,true));
        return summary.append("\n").append(state.position()).append(" at ").append(state.head().label()).toString();
    }

    private String replay(Commit source, boolean inverse, boolean skipEmpty) {
        require(source.parents().size() <= 1,"Choose a non-merge commit. Merge commits need a mainline parent.");
        var parent = source.parents().isEmpty() ? Map.<String,String>of() : state.commits().get(source.parents().getFirst()).files();
        var files = inverse ? apply(source.files(),parent) : apply(parent,source.files());
        if (skipEmpty && files.equals(state.head().files())) return "skipped (already applied)";
        require(!files.equals(state.head().files()),"No change to apply.");
        String subject = inverse ? "Revert \"" + source.message() + "\"" : source.message();
        return commit(subject,List.of(state.head().id()),files,files);
    }

    private Map<String,String> apply(Map<String,String> base, Map<String,String> incoming) {
        return apply(base,incoming,null);
    }

    private Map<String,String> apply(Map<String,String> base, Map<String,String> incoming, Map<String,Conflict> conflicts) {
        var merged = new TreeMap<>(state.head().files());
        for (String path : paths(base,incoming)) {
            String old = base.get(path), current = merged.get(path), next = incoming.get(path);
            if (Objects.equals(old,next)) continue;
            if (!Objects.equals(current,old) && !Objects.equals(current,next)) {
                require(conflicts != null,"Conflict in " + path + ". Operation stopped; no changes applied.");
                conflicts.put(path,new Conflict(old,current,next));
                continue;
            }
            if (next == null) merged.remove(path);
            else merged.put(path,next);
        }
        return merged;
    }

    private void clean() {
        require(state.work().equals(state.index()) && state.index().equals(state.head().files()),
                "This lab requires a clean working tree here. Commit your changes or undo the edit.");
    }

    private String stage(String path) {
        boolean all = path.equals(".");
        var pending = state.pending();
        require(all || state.work().containsKey(path) || state.index().containsKey(path)
                || pending != null && pending.unresolved().contains(path),"Unknown file. Try git status.");
        var staged = new TreeMap<>(all ? state.work() : state.index());
        if (!all) {
            if (state.work().containsKey(path)) staged.put(path,state.work().get(path));
            else staged.remove(path);
        }
        if (pending != null) {
            var left = new TreeSet<>(pending.unresolved());
            for (var file : pending.unresolved()) {
                if (!all && !file.equals(path)) continue;
                require(!pending.conflicts().get(file).markers().equals(staged.get(file)),"Resolve " + file + " before staging.");
                left.remove(file);
            }
            state = state.mergeState(new Pending(pending.name(),pending.tip(),pending.conflicts(),left));
        }
        state = state.files(staged,state.work());
        return state.status();
    }

    private String finishMerge(String message) {
        var pending = state.pending();
        require(pending != null,"No merge in progress.");
        require(pending.unresolved().isEmpty(),"Resolve and stage all conflicts first.");
        state = state.mergeState(null);
        return commit(message == null ? "Merge " + pending.name() : message,
                List.of(state.head().id(),pending.tip()),state.index(),state.work());
    }

    private String merge(String name) {
        require(state.pending()==null,"Finish or abort the current merge first.");
        int theirs = resolve(name), ours = state.head().id();
        var ancestors = state.ancestors(ours);
        if (ancestors.contains(theirs)) return "Already up to date.";
        clean();
        var incoming = state.commits().get(theirs).files();
        var other = state.ancestors(theirs);
        if (other.contains(ours)) {
            state = state.moveHead(state.commits(),theirs,incoming,incoming);
            return "Fast-forward: moved " + state.position() + " to C" + theirs + " without a new commit.";
        }
        ancestors.retainAll(other);
        int baseId = ancestors.iterator().next();
        require(state.ancestors(baseId).containsAll(ancestors),"Multiple merge bases are outside this lab.");
        var base = state.commits().get(baseId).files();
        var conflicts = new TreeMap<String,Conflict>();
        var merged = apply(base,incoming,conflicts);
        if (!conflicts.isEmpty()) {
            var work = new TreeMap<>(merged);
            conflicts.forEach((path,conflict) -> work.put(path,conflict.markers()));
            state = state.files(merged,work).mergeState(new Pending(name,theirs,conflicts,conflicts.keySet()));
            return "Conflict in " + String.join(", ",conflicts.keySet()) + ". Resolve, stage and continue, or git merge --abort.";
        }
        return commit("Merge " + name + " into " + (state.detached() ? "HEAD" : state.branch()),List.of(ours,theirs),merged,merged);
    }

    private String commit(String message, List<Integer> parents, Map<String,String> files, Map<String,String> work) {
        var commits = new ArrayList<>(state.commits());
        require(commits.size() < LIMIT, "100 commits reached. Reset to start over.");
        var next = new Commit(commits.size(),message,parents,files);
        commits.add(next);
        state = state.moveHead(commits,next.id(),files,work);
        return "[" + (state.detached() ? "detached" : state.branch()) + " " + next.label() + "] " + message;
    }

    private static void require(boolean valid, String reason) {
        if (!valid) throw new IllegalArgumentException(reason);
    }

    private static <T> Map<String,T> with(Map<String,T> map, String key, T value) {
        var copy = new HashMap<>(map);
        copy.put(key,value);
        return copy;
    }

    private static Set<String> paths(Map<String,String> old, Map<String,String> files) {
        var paths = new TreeSet<>(old.keySet());
        paths.addAll(files.keySet());
        return paths;
    }

    private static String changes(Map<String,String> old, Map<String,String> files) {
        return old.equals(files) ? "none" : paths(old,files).stream()
                .filter(k -> !Objects.equals(files.get(k),old.get(k))).collect(Collectors.joining(", "));
    }

    private static String diff(Map<String,String> old, Map<String,String> files) {
        return old.equals(files) ? "No file changes." : paths(old,files).stream()
                .filter(k -> !Objects.equals(files.get(k),old.get(k)))
                .map(k -> k + "\n" + (old.containsKey(k) ? "− " + old.get(k) + "\n" : "")
                        + (files.containsKey(k) ? "+ " + files.get(k) : ""))
                .collect(Collectors.joining("\n"));
    }
}
