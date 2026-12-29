package com.devlearn.practice;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public final class PracticeSession {
    public record Result(String output, boolean error, boolean solved) {}

    private static final String ROOT = "/home/student/project";
    private final PracticeService.Exercise exercise;
    private final Set<String> directories = new TreeSet<>();
    private String cwd;
    private boolean staged;
    private boolean committed;
    private boolean running;

    PracticeSession(PracticeService.Exercise exercise) {
        this.exercise = exercise;
        reset();
    }

    public void reset() {
        cwd = ROOT;
        directories.clear();
        directories.add("src");
        staged = exercise.id().equals("git-3") || exercise.id().equals("git-4");
        committed = false;
        running = false;
    }

    public String prompt() {
        return "student:" + cwd + " $ ";
    }

    public Result run(String input) {
        try {
            Command command = Command.parse(input);
            return switch (exercise.id().split("-")[0]) {
                case "git" -> git(command);
                case "docker" -> docker(command);
                default -> linux(command);
            };
        } catch (IllegalArgumentException error) {
            return error(error.getMessage());
        }
    }

    private Result result(String goal, String output) {
        return new Result(output, false, exercise.id().equals(goal));
    }

    private static Result error(String message) {
        return new Result(message, true, false);
    }

    private Result linux(Command command) {
        var args = command.args();
        boolean root = cwd.equals(ROOT);
        switch (command.name()) {
            case "pwd":
                if (args.isEmpty()) return result("linux-1", cwd);
                break;
            case "ls":
                boolean hidden = args.size() == 1 && Set.of("-A", "--almost-all", "-a", "--all").contains(args.getFirst());
                if (!hidden && !args.isEmpty()) break;
                String files = root ? (hidden ? ".gitignore  " : "") + "README.md  " + String.join("  ", directories)
                        : cwd.endsWith("/src") ? "Main.java" : "";
                boolean all = args.equals(List.of("-a")) || args.equals(List.of("--all"));
                if (all) files = ".  ..  " + files;
                return result(hidden && !all && root ? "linux-2" : "", files);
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
                return result(target.equals("src") ? "linux-3" : "", "");
            case "mkdir":
                boolean parents = args.size() == 2 && args.getFirst().equals("-p");
                if (!parents && args.size() != 1) break;
                String name = args.getLast().replaceFirst("^\\./", "").replaceFirst("/$", "");
                if (!root || !name.matches("[\\w-]+")) return error("mkdir: use a simple name in the project root.");
                if (!directories.add(name) && !parents) return error("mkdir: file exists.");
                return result(name.equals("docs") ? "linux-4" : "", "");
            default:
                return error("Unknown command. Try pwd, ls, cd or mkdir.");
        }
        return error("Check the options and number of arguments.");
    }

    private Result git(Command command) {
        if (!command.name().equals("git")) return error("Use git in this lab.");
        var args = command.args();
        if (args.equals(List.of("status"))) {
            String state = committed ? "nothing to commit, working tree clean"
                    : (staged ? "Changes to be committed:" : "Changes not staged for commit:") + "\n  modified: README.md";
            return result("git-1", "On branch main\n" + state);
        }
        if (args.equals(List.of("add", "README.md")) || args.equals(List.of("add", "./README.md"))) {
            staged = !committed;
            return result(staged ? "git-2" : "", "");
        }
        boolean cached = args.equals(List.of("diff", "--staged")) || args.equals(List.of("diff", "--cached"));
        if (cached || args.equals(List.of("diff"))) {
            if (committed || cached != staged) return result("", "");
            return result(cached ? "git-3" : "", "diff --git a/README.md b/README.md\n"
                    + "--- a/README.md\n+++ b/README.md\n@@ -1 +1,2 @@\n # Project\n+See docs for setup.");
        }
        if (args.size() == 3 && args.getFirst().equals("commit") && Set.of("-m", "--message").contains(args.get(1))) {
            if (!staged) return error("No staged changes. Use git add README.md first.");
            if (!args.getLast().equals("Update docs")) return error("Check the exact commit message before committing.");
            staged = false;
            committed = true;
            return result("git-4", "[main 4b01abc] Update docs\n 1 file changed, 1 insertion(+)");
        }
        return error("Check git arguments. Try status, add README.md, diff or commit -m with a quoted message.");
    }

    private Result docker(Command command) {
        if (!command.name().equals("docker")) return error("Use docker in this lab.");
        var args = command.args();
        if (args.equals(List.of("version"))) return result("docker-1", "Client: 27.0.3\nServer: 27.0.3");
        if (args.equals(List.of("images")) || args.equals(List.of("image", "ls"))) {
            return result("docker-2", "REPOSITORY   TAG     IMAGE ID\nnginx        1.27    7f553e8bbc89");
        }
        if (!args.isEmpty() && args.getFirst().equals("container")) args = args.subList(1, args.size());
        else if (!args.isEmpty() && args.getFirst().equals("ls")) return error("Try docker container ls.");
        if (!args.isEmpty() && Set.of("ps", "ls").contains(args.getFirst())) {
            boolean all = args.size() == 2 && Set.of("-a", "--all").contains(args.getLast());
            if (all || args.size() == 1) {
                String table = "CONTAINER ID   IMAGE        STATUS       NAMES";
                if (all || running) table += "\nba9f2a9de123   nginx:1.27   " + (running ? "Up" : "Exited (0)") + "   web";
                return result(all ? "docker-3" : "", table);
            }
        }
        if (args.equals(List.of("start", "web"))) {
            running = true;
            return result("docker-4", "web");
        }
        return error("Check docker arguments. Try version, image ls, ps or start web.");
    }
}
