package com.devlearn.mastery;

import com.devlearn.model.*;
import java.time.*;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Rebuildable advice, separate from checkpoint eligibility and XP. */
public record StudyPlan(LocalDate today, List<Item> items, int completedToday, int goal) {
    private static final int[] DAYS = {1,3,7,14,30};
    public enum Level { GUIDED, STANDARD, RECALL }
    public enum Focus { REPAIR, DUE, CHECKPOINT, PRACTICE, LEARN, SCHEDULED }
    public record Item(String subject, Lesson lesson, Focus focus, String reason, String exercise,
                       boolean ready, Level level, LocalDate due, List<QuizAttempt> history,
                       int retained, int delayed, boolean optional, Lesson prerequisite) {
        public String id() { return lesson.id(); }
        public String retention() {
            return delayed==0 ? "No delayed checks yet" : retained+"/"+delayed+" delayed checks passed";
        }
        public String label() {
            return switch (focus) {
                case REPAIR -> "Review";
                case DUE -> "Due";
                case CHECKPOINT -> "Topic quiz";
                case PRACTICE -> "Practice";
                case LEARN -> "Lesson";
                case SCHEDULED -> "Upcoming";
            };
        }
        @Override public String toString() {
            return label()+" · "+subject+" · "+lesson.title()+(optional?" (optional)":"");
        }

        /** Reorder the installed bank, never change its answer key or introduce new questions. */
        public Quiz practice(Quiz source) {
            if (!ready) throw new IllegalStateException("Topic is not ready.");
            Set<String> missed=history.isEmpty()?Set.of():history.getLast().missed();
            var questions=new ArrayList<>(source.questions());
            Collections.rotate(questions,-history.size());
            questions.sort(Comparator.comparing(q -> !missed.contains(q.id())));
            return new Quiz(source.courseId(),source.title(),questions);
        }
    }

    public String summary() {
        long due=items.stream().filter(i -> i.focus()==Focus.DUE).count();
        long weak=items.stream().filter(i -> i.focus()==Focus.REPAIR).count();
        return "Today · "+completedToday+"/"+goal+" topics passed   ·   "+weak+" to revisit   ·   "+due+" due";
    }

    public static StudyPlan build(Mastery mastery,UserProgress progress,LearningPath path,Clock clock) {
        var today=LocalDate.now(clock);
        long now=clock.millis();
        var records=Stream.concat(progress.attempts().stream(),progress.studyReviews().stream())
                .filter(a -> a.courseId().startsWith("topic:") && a.timestamp()<=now)
                .sorted(Comparator.comparingLong(QuizAttempt::timestamp))
                .collect(Collectors.groupingBy(a -> a.courseId().substring(6)));
        var rows=new ArrayList<Item>();
        int done=0, possible=0;
        for (var track : mastery.tracks()) for (var step : track.steps()) {
            if (!step.unlocked()) continue;
            String id=step.lesson().id();
            boolean ready=step.quizRequired() && path.topicReady(id);
            if (step.complete() && !ready) continue;
            var history=ready ? List.copyOf(records.getOrDefault(id,List.of())) : List.<QuizAttempt>of();
            LocalDate due=null;
            int interval=0, delayed=0, retained=0;
            boolean passedToday=false;
            for (var attempt : history) {
                var date=Instant.ofEpochMilli(attempt.timestamp()).atZone(clock.getZone()).toLocalDate();
                boolean pass=attempt.percent()>=Mastery.PASS;
                if (pass && date.equals(today)) passedToday=true;
                // Early repeats do not earn longer intervals. A lapse resets the schedule.
                if (due!=null && !date.isBefore(due)) {
                    delayed++;
                    if (pass) retained++;
                }
                if (!pass) { interval=0; due=null; }
                else if (due==null || !date.isBefore(due)) {
                    due=date.plusDays(DAYS[interval]);
                    interval=Math.min(interval+1,DAYS.length-1);
                }
            }
            if (passedToday) done++;
            if (step.quizRequired()) possible++;
            int latest=history.isEmpty()?-1:history.getLast().percent();
            Level level=latest<Mastery.PASS ? Level.GUIDED : interval>=2 && latest==100 ? Level.RECALL : Level.STANDARD;
            String exercise=step.labs().stream().filter(l -> !progress.exercises().contains(l)).findFirst().orElse("");
            Focus focus;
            String reason;
            if (!step.read()) {
                focus=Focus.LEARN;
                reason=progress.recent().contains(id)?"Resume this lesson and mark it complete.":"Start this unlocked lesson.";
            } else if (!exercise.isEmpty()) {
                focus=Focus.PRACTICE;
                reason=(step.labs().size()-step.done())+" required exercises left. Try the next one without a hint.";
            } else if (latest>=0 && latest<Mastery.PASS) {
                focus=Focus.REPAIR;
                reason="Latest check: "+latest+"%. Revisit the lesson."
                        +(history.getLast().missed().isEmpty()?"":" Missed questions come first in adaptive practice.");
            } else if (!step.quizPassed()) {
                focus=Focus.CHECKPOINT;
                reason="Ready for the full topic quiz. Score at least 80% for checkpoint credit.";
            } else if (due==null || !due.isAfter(today)) {
                focus=Focus.DUE;
                reason="Refresh this topic after a break. Your earlier pass still counts.";
            } else {
                focus=Focus.SCHEDULED;
                reason="Next spaced review: "+due+". Earlier practice is optional.";
            }
            Lesson prerequisite=focus==Focus.REPAIR ? path.roadmap().required(id).stream()
                    .filter(path::unlocked).map(path.roadmap()::lesson).findFirst().orElse(null) : null;
            rows.add(new Item(track.course().title(),step.lesson(),focus,reason,exercise,ready,level,due,
                    history,retained,delayed,path.roadmap().optional(id),prerequisite));
        }
        rows.sort(Comparator.comparing(Item::focus)
                .thenComparing(Item::due,Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Item::optional)
                .thenComparingInt(i -> {
                    int rank=progress.recent().indexOf(i.id());
                    return rank<0?Integer.MAX_VALUE:rank;
                }));
        return new StudyPlan(today,List.copyOf(rows),Math.min(done,3),Math.min(possible,3));
    }
}
