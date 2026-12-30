package com.devlearn.practice;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class PracticeServiceTest {
    private final PracticeService service;

    PracticeServiceTest() throws IOException {
        service = new PracticeService();
    }

    @Test void catalogHasUniqueNamedLabsWithInstructions() {
        assertThat(service.exercises()).hasSizeGreaterThanOrEqualTo(12).allSatisfy(lab -> {
            assertThat(lab.toString()).isNotBlank();
            assertThat(lab.lessonId()).isNotBlank();
            assertThat(lab.goal()).isNotBlank();
            assertThat(lab.hint()).isNotBlank();
            for (String answer : lab.answers()) {
                var result = service.start(lab.id()).run(answer);
                assertThat(result.solved()).as(lab.id()).isTrue();
                if (lab.engine().equals("challenge")) assertThat(result.output()).isEqualTo(lab.output());
            }
        }).extracting(PracticeService.Exercise::id).doesNotHaveDuplicates();
        assertThatThrownBy(() -> service.start("other")).isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            linux-1|pwd
            linux-2|ls -A
            linux-2|ls --almost-all
            linux-3|cd src
            linux-3|cd ./src/
            linux-4|mkdir docs
            linux-4|mkdir -p ./docs/
            git-1|git status
            git-2|git add README.md
            git-2|git add ./README.md
            git-3|git diff --staged
            git-3|git diff --cached
            git-4|git commit -m "Update docs"
            git-4|git commit --message 'Update docs'
            docker-1|docker version
            docker-2|docker image ls
            docker-2|docker images
            docker-3|docker ps -a
            docker-3|docker container ls --all
            docker-4|docker start web
            docker-4|docker container start web
            """)
    void acceptsEquivalentCommands(String id, String command) {
        var result = service.start(id).run("\t  " + command.replaceFirst(" ", "   \t ") + "  ");
        assertThat(result.error()).isFalse();
        assertThat(result.solved()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "mkdir docs; pwd", "mkdir docs && pwd", "mkdir docs|ls",
            "mkdir docs >out", "mkdir docs\npwd", "mkdir $(pwd)", "mkdir `pwd`", "mkdir \"docs",
            "mkdir docs'", "mkdir 'docs'junk", "mkdir ../docs", "mkdir docs # comment", "mkdir /docs"})
    void rejectsEntireInvalidLineBeforeMutation(String line) {
        var shell = service.start("linux-4");
        var result = shell.run(line);
        assertThat(result.error()).isTrue();
        assertThat(result.solved()).isFalse();
        assertThat(shell.run("ls").output()).doesNotContain("docs");
    }

    @Test void listingWithDirectoryReferencesIsNotAlmostAll() {
        var shell = service.start("linux-2");
        for (String input : List.of("ls -a", "ls --all")) {
            var result = shell.run(input);
            assertThat(result.output()).contains("..", ".gitignore");
            assertThat(result.solved()).isFalse();
        }
    }

    @Test void linuxTracksOnlyVirtualDirectoriesWithinEachSession() {
        var shell = service.start("linux-4");
        assertThat(shell.run("ls --all").output()).contains(".gitignore", "..");
        assertThat(shell.run("mkdir notes").solved()).isFalse();
        assertThat(shell.run("mkdir docs").solved()).isTrue();
        assertThat(shell.run("mkdir docs").error()).isTrue();
        assertThat(shell.run("ls").output()).contains("docs", "notes");
        assertThat(service.start("linux-4").run("ls").output()).doesNotContain("docs");
        shell.run("cd docs");
        assertThat(shell.run("ls").output()).isEmpty();
        assertThat(shell.run("cd src").error()).isTrue();
        shell.run("cd ..");
        shell.run("cd /home/student/project/src");
        assertThat(shell.prompt()).contains("/src");
        assertThat(shell.run("pwd").output()).isEqualTo("/home/student/project/src");
        assertThat(shell.run("ls").output()).contains("Main.java");
        shell.reset();
        assertThat(shell.prompt()).doesNotContain("/src");
        assertThat(shell.run("ls").output()).doesNotContain("docs");
        for (String bad : List.of("pwd x", "ls -z", "cd missing", "cd", "mkdir", "whoami")) {
            assertThat(shell.run(bad).error()).as(bad).isTrue();
        }
    }

    @Test void stagingMovesDiffAndCommitConsumesIt() {
        var shell = service.start("git-2");
        assertThat(shell.run("git status").output()).contains("not staged");
        assertThat(shell.run("git diff").output()).contains("+See docs");
        assertThat(shell.run("git commit -m 'Update docs'").error()).isTrue();
        assertThat(shell.run("git add README.md").solved()).isTrue();
        assertThat(shell.run("git status").output()).contains("to be committed");
        assertThat(shell.run("git diff").output()).isEmpty();
        assertThat(shell.run("git diff --cached").output()).contains("+See docs");
        for (String bad : List.of("status", "git commit -m Update docs", "git commit -m 'Update  docs'",
                "git commit -m 'Update docs' && pwd", "git add other")) {
            assertThat(shell.run(bad).error()).as(bad).isTrue();
        }
        assertThat(shell.run("git commit -m 'Update docs'").output()).contains("1 insertion");
        assertThat(shell.run("git status").output()).contains("clean");
        assertThat(shell.run("git diff --cached").output()).isEmpty();
        assertThat(service.start("git-2").run("git status").output()).contains("not staged");
        var commit = service.start("git-4");
        assertThat(commit.run("git commit -m 'Update docs'").solved()).isTrue();
        commit.reset();
        assertThat(commit.run("git status").output()).contains("to be committed");
    }

    @Test void dockerDistinguishesStoppedAndRunningContainers() {
        var shell = service.start("docker-4");
        assertThat(shell.run("docker ps").output()).doesNotContain("web");
        assertThat(shell.run("docker ps -a").output()).contains("Exited", "web");
        for (String bad : List.of("ps", "docker", "docker ls -a", "docker ps -z", "docker start other")) {
            assertThat(shell.run(bad).error()).as(bad).isTrue();
        }
        assertThat(shell.run("docker start web").solved()).isTrue();
        assertThat(shell.run("docker ps").output()).contains("Up", "web");
        shell.reset();
        assertThat(shell.run("docker ps").output()).doesNotContain("web");
    }
}
