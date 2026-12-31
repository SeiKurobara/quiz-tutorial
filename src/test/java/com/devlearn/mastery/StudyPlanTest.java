package com.devlearn.mastery;

import com.devlearn.model.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static com.devlearn.mastery.StudyPlan.Focus.*;

class StudyPlanTest {
    private static final ZoneId ZONE=ZoneId.of("Asia/Manila");
    private static final LocalDate START=LocalDate.of(2026,12,31);
    private static final List<Course> COURSES=List.of(course("git","a","b"),course("linux","c","d"));
    private static final Set<String> TOPICS=Set.of("a","b","c","d");
    private static final Map<String,List<String>> LABS=Map.of("c",List.of("c1","c2"));

    private static Course course(String id,String first,String second) {
        var lessons=List.of(first,second).stream().map(k -> new Lesson(k,k,"objective","text",
                List.of(new Example("ls","list")),"mistake","tip","practice","check","answer")).toList();
        return new Course(id,id,"description","Easy",10,List.of(new CourseModule("Module",lessons)));
    }

    private static QuizAttempt score(String topic,int day,int correct) {
        return new QuizAttempt(topic+day+"-"+correct,"topic:"+topic,correct,5,
                START.plusDays(day).atTime(10,0).atZone(ZONE).toInstant().toEpochMilli());
    }
    private StudyPlan plan(UserProgress p,int day) {
        var path=new LearningPath(COURSES,p,LABS,TOPICS);
        var mastery=Mastery.from(COURSES,p,LABS,TOPICS,path);
        return StudyPlan.build(mastery,p,path,Clock.fixed(START.plusDays(day).atTime(12,0).atZone(ZONE).toInstant(),ZONE));
    }
    private UserProgress progress(List<QuizAttempt> graded,List<QuizAttempt> practice) {
        return new UserProgress(Set.of("a","c"),Set.of("c1","c2"),graded,List.of(),Set.of(),Set.of(),Set.of(),Set.of(),practice);
    }
    private StudyPlan.Item topic(StudyPlan plan,String id) {
        return plan.items().stream().filter(i -> i.id().equals(id)).findFirst().orElseThrow();
    }

    @Test void suggestsOnlyUnlockedWorkAndFindsTheFirstUnfinishedLab() {
        var p=new UserProgress(Set.of("c"),Set.of("c1"),List.of(),List.of());
        var result=plan(p,0);
        assertThat(result.items()).extracting(StudyPlan.Item::id).containsExactly("c","a");
        assertThat(topic(result,"c").exercise()).isEqualTo("c2");
        assertThat(topic(result,"c").focus()).isEqualTo(PRACTICE);
        assertThat(topic(result,"a").focus()).isEqualTo(LEARN);
        assertThat(result.items()).noneMatch(StudyPlan.Item::ready);
        assertThat(result.goal()).isEqualTo(2);
    }

    @Test void practiceCountsOncePerDayButCannotUnlockOrAwardXp() {
        var p=progress(List.of(),List.of(score("a",0,4),score("a",0,5)));
        var result=plan(p,0);
        assertThat(result.completedToday()).isOne();
        assertThat(topic(result,"a").focus()).isEqualTo(CHECKPOINT);
        assertThat(result.items()).extracting(StudyPlan.Item::id).doesNotContain("b");
        assertThat(Mastery.from(COURSES,p,LABS,TOPICS)).isEqualTo(Mastery.from(COURSES,progress(List.of(),List.of()),LABS,TOPICS));
        assertThat(plan(p,1).completedToday()).isZero();
    }

    @Test void distinctOnTimeSuccessesExtendIntervalsButEarlyRepeatsDoNot() {
        var p=progress(List.of(score("a",0,4)),List.of(score("a",2,5),score("a",1,5)));
        var row=topic(plan(p,2),"a");
        assertThat(row.due()).isEqualTo(START.plusDays(4));
        assertThat(row.focus()).isEqualTo(SCHEDULED);
        assertThat(row.level()).isEqualTo(StudyPlan.Level.RECALL);
        assertThat(row.retention()).contains("1/1");
        assertThat(plan(p,4).items().getFirst().focus()).isEqualTo(DUE);
        var longRun=progress(List.of(score("a",0,5)),List.of(score("a",1,5),score("a",4,5),score("a",11,5),score("a",25,5),score("a",55,5)));
        assertThat(topic(plan(longRun,55),"a").due()).isEqualTo(START.plusDays(85));
    }

    @Test void laterLapsePrioritizesRepairWithoutRelockingAndResetsSpacing() {
        var p=progress(List.of(score("a",0,5),score("c",0,5)),List.of(score("a",1,2),score("a",2,4)));
        var result=plan(p,1);
        assertThat(result.items()).extracting(StudyPlan.Item::id).containsExactly("a","c","b","d");
        var a=result.items().getFirst();
        assertThat(a.focus()).isEqualTo(REPAIR);
        assertThat(a.level()).isEqualTo(StudyPlan.Level.GUIDED);
        assertThat(a.retention()).contains("0/1");
        var recovered=topic(plan(p,2),"a");
        assertThat(recovered.due()).isEqualTo(START.plusDays(3));
        assertThat(recovered.level()).isEqualTo(StudyPlan.Level.STANDARD);
    }

    @Test void weakFollowUpPointsToTheUnlockedPrerequisite() {
        var p=new UserProgress(Set.of("a","b"),Set.of(),List.of(score("a",0,5),score("b",1,2)),List.of());
        var result=plan(p,1);
        assertThat(result.items().getFirst().id()).isEqualTo("b");
        assertThat(topic(result,"b").prerequisite().id()).isEqualTo("a");
    }

    @Test void noQuestionInferenceFromLegacyOrCourseScoresAndMissedItemsLead() {
        var failed=new QuizAttempt("fail","topic:a",1,3,score("a",0,1).timestamp(),Set.of("third","gone"));
        var p=progress(List.of(new QuizAttempt("foundation","linux",0,5,2),failed,score("removed",0,5)),List.of());
        var result=plan(p,0);
        assertThat(topic(result,"c").history()).isEmpty();
        assertThat(result.completedToday()).isZero();
        var questions=List.of("first","second","third").stream().map(id -> new Question(id,QuestionType.COMMAND,
                id,List.of(),List.of("ls"),"explanation")).toList();
        var source=new Quiz("git","Commands",questions);
        var practice=topic(result,"a").practice(source);
        assertThat(practice.questions()).containsExactlyInAnyOrderElementsOf(questions);
        assertThat(practice.questions().getFirst().id()).isEqualTo("third");
        assertThat(source.questions().getFirst().id()).isEqualTo("first");
    }
}
