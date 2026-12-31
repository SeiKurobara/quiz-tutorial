package com.devlearn.practice;

import org.junit.jupiter.api.Test;
import static com.devlearn.practice.LinuxSandbox.Mode.*;
import static com.devlearn.practice.LinuxSandbox.ROOT;
import static org.assertj.core.api.Assertions.*;

class LinuxSandboxTest {
    private final LinuxSandbox lab=new LinuxSandbox(FREE);
    private String run(String line) {
        var result=lab.run(line);
        assertThat(result.error()).as("%s: %s",line,result.output()).isFalse();
        return result.output();
    }
    private void reject(String line) {
        var before=lab.state();
        assertThat(lab.run(line).error()).as(line).isTrue();
        assertThat(lab.state()).isSameAs(before);
    }

    @Test void guidesSolveOnlyTheirOwnFreshRepositories() {
        for (var mode : LinuxSandbox.Mode.values()) {
            var session=new LinuxSandbox(mode);
            var start=session.state();
            assertThat(session.solved()).isFalse();
            mode.guide.lines().forEach(command -> assertThat(session.run(command).error()).as(command).isFalse());
            assertThat(session.solved()).as(mode.name()).isEqualTo(mode!=FREE);
            session.reset();
            assertThat(session.state()).isEqualTo(start);
            assertThat(session.canUndo()).isFalse();
        }
        var alternative=new LinuxSandbox(STREAMS);
        alternative.run("grep ERROR < app.log > errors.txt");
        assertThat(alternative.solved()).isTrue();
        alternative.run("echo extra >> errors.txt");
        assertThat(alternative.solved()).isFalse();
        alternative.run("undo");
        assertThat(alternative.solved()).isTrue();
    }

    @Test void virtualFilesFollowRelativeAndAbsolutePaths() {
        assertThat(run("pwd")).isEqualTo(ROOT+"\n");
        assertThat(run("ls")).contains("src/").doesNotContain(".env");
        assertThat(run("ls -la .")).contains("-rw-r--r--","drwxr-xr-x",".env");
        run("mkdir notes");
        run("touch notes/a");
        run("echo 'hello world' > notes/a");
        run("echo next >> notes/a");
        run("cd notes");
        run("cp a ../src");
        run("mv a b");
        assertThat(run("cat ./b")).isEqualTo("hello world\nnext\n");
        run("mv b ../src");
        run("cd ..");
        assertThat(run("ls src")).isEqualTo("a\nb\n");
        reject("rmdir src");
        run("rmdir notes");
        run("cd "+ROOT+"/src");
        run("rm a");
        assertThat(run("cat b")).contains("hello");
        run("cd");
        assertThat(lab.state().cwd()).isEqualTo(ROOT);
        assertThatThrownBy(() -> lab.state().files().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test void ownershipAndTraversalAreEnforced() {
        reject("echo overwrite > secret.txt");
        run("sudo chown root secret.txt");
        reject("chmod 777 secret.txt");
        reject("cat secret.txt");
        run("sudo chown student secret.txt");
        run("chmod 600 secret.txt");
        assertThat(run("ls -l")).contains("-rw-------  student  student  secret.txt");
        run("chmod 500 src");
        reject("touch src/private");
        run("chmod 000 src");
        reject("cd src");
        reject("ls src");
        reject("cat src/a");
        run("chmod 755 src");
        run("cp secret.txt src/safe");
        assertThat(run("ls -l src")).contains("-rw-------");
    }

    @Test void pipelineSeparatesLiteralTextInputOutputAndErrors() {
        var result=lab.run("grep ERROR < app.log | sort | wc -l > total");
        assertThat(result.trace()).hasSize(5);
        assertThat(result.trace().get(2)).containsSubsequence("offline","timeout");
        assertThat(run("cat total")).isEqualTo("2\n");
        assertThat(run("echo 'a | b > c'")).isEqualTo("a | b > c\n");
        assertThat(run("cat absent 2> failure")).isEmpty();
        assertThat(run("cat failure")).contains("No such file");
        assertThat(run("cat total 2> failure")).isEqualTo("2\n");
        assertThat(run("cat failure")).isEmpty();
        reject("mkdir bad | sort");
        reject("mkdir bad > secret.txt");
        reject("cat total | bogus > total");
        assertThat(run("cat total")).isEqualTo("2\n");
    }

    @Test void environmentIsSessionLocalAndExpansionDoesNotReparseOperators() {
        run("export PATH=/virtual/bin:$PATH");
        assertThat(run("printenv PATH")).isEqualTo("/virtual/bin:/usr/bin:/bin\n");
        run("export 'NOTE=hello | kill 203'");
        assertThat(run("echo \"$NOTE\"")).isEqualTo("hello | kill 203\n");
        assertThat(run("echo '$NOTE'")).isEqualTo("$NOTE\n");
        assertThat(run("printenv")).contains("USER=student","HOME="+ROOT);
        assertThat(run("printenv PWD")).isEqualTo(ROOT+"\n");
        assertThat(new LinuxSandbox(FREE).state().env()).doesNotContainKey("NOTE");
        assertThat(lab.state().jobs()).containsKey(203);
    }

    @Test void serviceLifecycleHasOneProcessAndAnUndoableJournal() {
        assertThat(run("ps")).contains("203 100 85","204 1 3");
        run("systemctl start web");
        assertThat(lab.state().jobs()).hasSize(4);
        run("kill 204");
        assertThat(run("systemctl status web")).contains("inactive");
        run("systemctl start web");
        run("systemctl restart web");
        assertThat(lab.state().jobs()).containsKey(206).doesNotContainKeys(204,205);
        assertThat(run("journalctl -u web")).containsSubsequence("terminated","started","stopped","started");
        run("systemctl stop web");
        run("undo");
        assertThat(lab.state().active()).isTrue();
        reject("kill 1");
        reject("kill 100");
        reject("kill 999");
    }

    @Test void invalidInputIsAtomicAndCannotAddressHostResources() {
        for (var command : new String[]{"undo","","pwd; ls","echo $(pwd)","cd ..","ls /","cat /etc/passwd",
                "cat "+ROOT+"/../private","cd missing","mv README.md README.md","touch missing/a","cp src copy",
                "rm src","rmdir .","echo ok > ../outside","ls -x","sudo whoami","sudo chown admin app.log",
                "chmod 999 app.log","touch a\npwd","echo \"incomplete","ls |","| ls","wc -c","grep","cat <",
                "echo hi >","export HOME=other","echo a".repeat(60),"echo hi | cat | cat | cat | cat | cat | cat | cat | cat"})
            reject(command);
        for (int i=0;i<60;i++) run("touch f"+i);
        for (int i=0;i<50;i++) run("undo");
        reject("undo");
        for (int i=0;i<40;i++) run("echo "+"a".repeat(200)+" >> big");
        reject("echo "+"b".repeat(200)+" >> big");
    }
}
