package com.devlearn.practice;

import org.junit.jupiter.api.Test;
import static com.devlearn.practice.DockerSandbox.Mode.*;
import static org.assertj.core.api.Assertions.*;

class DockerSandboxTest {
    private final DockerSandbox lab=new DockerSandbox(FREE);
    private String run(String command) {
        var result=lab.run(command);
        assertThat(result).as(command).doesNotStartWith("Error:");
        return result;
    }
    private void reject(String command) {
        var before=lab.state();
        assertThat(lab.run(command)).as(command).startsWith("Error:");
        assertThat(lab.state()).isSameAs(before);
    }

    @Test void allGuidesMatchTheirGoalsAndResetIsLocal() {
        for (var mode : DockerSandbox.Mode.values()) {
            var session=new DockerSandbox(mode);
            var start=session.state();
            assertThat(session.solved()).as(mode.name()).isFalse();
            mode.guide.lines().forEach(cmd -> assertThat(session.run(cmd)).as(cmd).doesNotStartWith("Error:"));
            assertThat(session.solved()).as(mode.name()).isEqualTo(mode!=FREE);
            session.reset();
            assertThat(session.state()).isEqualTo(start);
            assertThat(session.canUndo()).isFalse();
        }
        var alternative=new DockerSandbox(PORT);
        alternative.run("docker create -p 8080:80 --name web nginx:alpine");
        assertThat(alternative.run("docker start web")).contains("already in use");
        alternative.run("docker stop old");
        alternative.run("docker start web");
        assertThat(alternative.solved()).isTrue();
        alternative.run("undo");
        assertThat(alternative.solved()).isFalse();
    }

    @Test void portReservationAndLifecycleAreIndependentOfContainerExistence() {
        run("docker create --name a -p 8080:80 nginx:alpine");
        assertThat(run("docker ps")).isEmpty();
        assertThat(run("docker ps -a")).contains("created");
        run("docker start a");
        reject("docker run --name b -v transient:/data -p 8080:80 nginx:alpine");
        assertThat(lab.state().volumes()).isEmpty();
        reject("docker rm a");
        run("docker restart a");
        assertThat(run("docker port a")).contains("8080","80");
        assertThat(run("docker inspect a")).contains("Listening on 80","running");
        run("docker stop a");
        assertThat(run("docker logs a")).contains("Stopped");
        assertThat(run("docker run --name b -p 8080:90 nginx:alpine")).contains("No listener");
        reject("docker start a");
        run("docker rm a");
        reject("docker inspect a");
    }

    @Test void rebuildPinsExistingImagesAndDoesNotPublishExposedPorts() {
        run("edit index.html 'First page'");
        run("docker build -t site:v1 .");
        run("docker run --name first site:v1");
        run("edit index.html Second");
        run("docker build -t site:v1 .");
        run("docker run --name next site:v1");
        assertThat(run("docker inspect first")).contains("First page","private").doesNotContain("Second");
        assertThat(run("docker inspect next")).contains("Second");
        assertThatThrownBy(() -> lab.state().images().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test void nameDiscoveryRequiresSharedCustomNetworkAndCorrectInternalPort() {
        run("docker run --name client nginx:alpine");
        run("docker run --name db -p 9000:6379 redis:alpine");
        reject("probe client db:6379");
        run("docker network create team");
        run("docker network connect team client");
        run("docker network connect team db");
        assertThat(run("docker network inspect team")).contains("client","db");
        reject("probe client db:9000");
        assertThat(run("probe client db:6379")).contains("Connected");
        reject("docker network rm team");
        run("docker network disconnect team db");
        reject("probe client db:6379");
        run("docker network disconnect team client");
        run("docker network rm team");
        assertThat(run("docker network ls")).isEqualTo("bridge");
    }

    @Test void namedVolumesOutliveContainersButPrivateLayersDoNot() {
        run("docker volume create store");
        run("docker run --name a -v store:/data redis:alpine");
        run("write a 'shared note'");
        run("docker stop a");
        reject("docker volume rm store");
        run("docker rm a");
        run("docker run --name b -v store:/data redis:alpine");
        assertThat(run("read b")).contains("shared note");
        run("docker run --name a redis:alpine");
        run("write a scratch");
        run("docker stop a");
        run("docker rm a");
        run("docker run --name a redis:alpine");
        assertThat(run("read a")).doesNotContain("scratch");
        assertThat(run("docker volume inspect store")).contains("b");
    }

    @Test void composeRollsBackPartialStartupAndReusesDataUntilExplicitRemoval() {
        run("docker run --name blocking -p 8080:80 nginx:alpine");
        reject("docker compose up -d");
        assertThat(lab.state().networks()).containsExactly("bridge");
        run("docker stop blocking");
        run("docker compose up -d");
        var before=lab.state();
        run("docker compose up -d");
        assertThat(lab.state()).isEqualTo(before);
        run("write demo-cache-1 records");
        run("docker network disconnect demo_default demo-web-1");
        run("docker compose up -d");
        assertThat(run("probe demo-web-1 cache:6379")).contains("Connected");
        run("docker compose down");
        assertThat(lab.state().containers()).containsOnlyKeys("blocking");
        run("docker compose up -d");
        assertThat(run("read demo-cache-1")).contains("records");
        run("docker compose down -v");
        assertThat(lab.state().volumes()).isEmpty();
    }

    @Test void boundsAndUnsupportedHostOperationsLeaveNoChanges() {
        for (var bad : new String[]{"undo","docker","docker run","docker run nginx:alpine sh","docker run --name a --name b nginx:alpine",
                "docker run --name ../x nginx:alpine","docker run -p 0:80 nginx:alpine","docker run -p 8080:65536 nginx:alpine",
                "docker run -v /tmp:/data nginx:alpine","docker run -v /var/run/docker.sock:/var/run/docker.sock nginx:alpine",
                "docker run --network host nginx:alpine","docker run --privileged nginx:alpine","docker run --memory 1m nginx:alpine",
                "docker run --cpus 0 nginx:alpine","docker build -t x ..","docker pull remote","docker compose -f file up",
                "docker exec web sh","docker ps; pwd","docker ps | cat","docker run unknown","docker network rm bridge","x".repeat(301)})
            reject(bad);
        for (int i=0;i<24;i++) run("docker run -d nginx:alpine");
        reject("docker run -d nginx:alpine");
        for (int i=0;i<60;i++) run("docker restart box1");
        assertThat(lab.state().containers().get("box1").logs()).hasSize(20);
        assertThat(lab.state().containers().get("box1").starts()).isEqualTo(61);
        for (int i=0;i<50;i++) run("undo");
        assertThat(lab.state().containers().get("box1").starts()).isEqualTo(11);
        reject("undo");
    }
}
