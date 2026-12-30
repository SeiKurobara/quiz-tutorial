package com.devlearn.practice;

import com.devlearn.practice.PracticeSession.Result;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

abstract class ShellEngine implements PracticeEngine {
    static final String ROOT = "/home/student/project";
    private final String goal;

    ShellEngine(PracticeService.Exercise exercise) {
        goal = exercise.answers().getFirst();
    }

    public String prompt() {
        return "student:" + ROOT + " $ ";
    }

    public Result run(String input) {
        try {
            return execute(Command.parse(input));
        } catch (IllegalArgumentException error) {
            return error(error.getMessage());
        }
    }

    abstract Result execute(Command command);

    final Result result(String action, String output) {
        return new Result(output, false, goal.equals(action));
    }

    static Result error(String message) {
        return new Result(message, true, false);
    }

}

final class LinuxEngine extends ShellEngine {
    private final Set<String> directories = new TreeSet<>();
    private String cwd = ROOT;

    LinuxEngine(PracticeService.Exercise exercise) {
        super(exercise);
        directories.add("src");
    }

    @Override public String prompt() {
        return "student:" + cwd + " $ ";
    }

    @Override Result execute(Command command) {
        var args = command.args();
        boolean root = cwd.equals(ROOT);
        switch (command.name()) {
            case "pwd":
                if (args.isEmpty()) return result("pwd", cwd);
                break;
            case "ls":
                boolean hidden = args.size() == 1 && Set.of("-A", "--almost-all", "-a", "--all").contains(args.getFirst());
                if (!hidden && !args.isEmpty()) break;
                String files = root ? (hidden ? ".gitignore  " : "") + "README.md  " + String.join("  ", directories)
                        : cwd.endsWith("/src") ? "Main.java" : "";
                boolean all = args.equals(List.of("-a")) || args.equals(List.of("--all"));
                if (all) files = ".  ..  " + files;
                return result(hidden && !all && root ? "ls -A" : "", files);
            case "cd":
                if (args.size() != 1) break;
                String path = args.getFirst().replaceFirst("/$", "");
                if (path.equals(ROOT) || (!root && path.equals(".."))) {
                    cwd = ROOT;
                    return result("", "");
                }
                String target = path.replaceFirst("^\\./", "");
                if (path.startsWith(ROOT + "/")) target = path.substring(ROOT.length() + 1);
                else if (!root) return error("cd: return to the project with cd .. first.");
                if (!directories.contains(target)) return error("cd: no such directory.");
                cwd = ROOT + "/" + target;
                return result(target.equals("src") ? "cd src" : "", "");
            case "mkdir":
                boolean parents = args.size() == 2 && args.getFirst().equals("-p");
                if (!parents && args.size() != 1) break;
                String name = args.getLast().replaceFirst("^\\./", "").replaceFirst("/$", "");
                if (!root || !name.matches("[\\w-]+")) return error("mkdir: use a simple name in the project root.");
                if (!directories.add(name) && !parents) return error("mkdir: file exists.");
                return result(name.equals("docs") ? "mkdir docs" : "", "");
            default:
                return error("Unknown command. Try pwd, ls, cd or mkdir.");
        }
        return error("Check the options and number of arguments.");
    }

}

final class GitEngine extends ShellEngine {
    private static final String DIFF = "git diff --staged";
    private static final String COMMIT = "git commit -m \"Update docs\"";
    private boolean staged;
    private boolean committed;

    GitEngine(PracticeService.Exercise exercise) {
        super(exercise);
        String goal = exercise.answers().getFirst();
        staged = DIFF.equals(goal) || COMMIT.equals(goal);
    }

    @Override Result execute(Command command) {
        if (!command.name().equals("git")) return error("Use git in this lab.");
        var args = command.args();
        if (args.equals(List.of("status"))) {
            String state = committed ? "nothing to commit, working tree clean"
                    : (staged ? "Changes to be committed:" : "Changes not staged for commit:") + "\n  modified: README.md";
            return result("git status", "On branch main\n" + state);
        }
        if (args.equals(List.of("add", "README.md")) || args.equals(List.of("add", "./README.md"))) {
            staged = !committed;
            return result(staged ? "git add README.md" : "", "");
        }
        boolean cached = args.equals(List.of("diff", "--staged")) || args.equals(List.of("diff", "--cached"));
        if (cached || args.equals(List.of("diff"))) {
            if (committed || cached != staged) return result("", "");
            return result(cached ? DIFF : "", "diff --git a/README.md b/README.md\n"
                    + "--- a/README.md\n+++ b/README.md\n@@ -1 +1,2 @@\n # Project\n+See docs for setup.");
        }
        if (args.size() == 3 && args.getFirst().equals("commit") && Set.of("-m", "--message").contains(args.get(1))) {
            if (!staged) return error("No staged changes. Use git add README.md first.");
            if (!args.getLast().equals("Update docs")) return error("Check the exact commit message before committing.");
            staged = false;
            committed = true;
            return result(COMMIT, "[main 4b01abc] Update docs\n 1 file changed, 1 insertion(+)");
        }
        return error("Check git arguments. Try status, add README.md, diff or commit -m with a quoted message.");
    }

}

final class DockerEngine extends ShellEngine {
    private boolean running;

    DockerEngine(PracticeService.Exercise exercise) {
        super(exercise);
    }

    @Override Result execute(Command command) {
        if (!command.name().equals("docker")) return error("Use docker in this lab.");
        var args = command.args();
        if (args.equals(List.of("version"))) return result("docker version", "Client: 27.0.3\nServer: 27.0.3");
        if (args.equals(List.of("images")) || args.equals(List.of("image", "ls"))) {
            return result("docker image ls", "REPOSITORY   TAG     IMAGE ID\nnginx        1.27    7f553e8bbc89");
        }
        if (!args.isEmpty() && args.getFirst().equals("container")) args = args.subList(1, args.size());
        else if (!args.isEmpty() && args.getFirst().equals("ls")) return error("Try docker container ls.");
        if (!args.isEmpty() && Set.of("ps", "ls").contains(args.getFirst())) {
            boolean all = args.size() == 2 && Set.of("-a", "--all").contains(args.getLast());
            if (all || args.size() == 1) {
                String table = "CONTAINER ID   IMAGE        STATUS       NAMES";
                if (all || running) table += "\nba9f2a9de123   nginx:1.27   " + (running ? "Up" : "Exited (0)") + "   web";
                return result(all ? "docker ps -a" : "", table);
            }
        }
        if (args.equals(List.of("start", "web"))) {
            running = true;
            return result("docker start web", "web");
        }
        return error("Check docker arguments. Try version, image ls, ps or start web.");
    }
}
