package com.devlearn.practice;

import java.util.List;
import com.devlearn.practice.PracticeSession.Result;

/** Ordered, scripted checkpoints. Each session owns its own cursor. */
final class ProjectEngine implements PracticeEngine {
    private final List<String> commands;
    private final String[] feedback;
    private int step;

    ProjectEngine(PracticeService.Exercise lab) {
        commands = lab.answers().stream().map(ChallengeEngine::normalize).toList();
        feedback = lab.output().split("\n");
    }

    @Override public String prompt() {
        return step == commands.size() ? "Finished · Reset to replay" : (step + 1) + "/" + commands.size() + " > ";
    }

    @Override public Result run(String input) {
        if (step == commands.size()) return new Result("Reset to start again.", true, false);
        if (!commands.get(step).equals(ChallengeEngine.normalize(input))) {
            return new Result("Check this step's syntax. Your previous steps are saved for this session.", true, false);
        }
        return new Result(feedback[step++], false, step == commands.size());
    }
}
