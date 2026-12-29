package com.devlearn.controller;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class NavigationControllerTest {
    private final NavigationController navigation = new NavigationController();

    @Test
    void onlyNotifiesWhenDestinationChanges() {
        var changes = new ArrayList<Page>();
        navigation.setOnChange(changes::add);
        navigation.navigate(Page.DASHBOARD);
        navigation.navigate(Page.COURSES);
        navigation.navigate(Page.COURSES);
        navigation.navigate(Page.PROGRESS);
        assertThat(changes).containsExactly(Page.COURSES, Page.PROGRESS);
        assertThat(navigation.current()).isEqualTo(Page.PROGRESS);
    }

    @Test
    void invalidDestinationPreservesSelectedPage() {
        navigation.navigate(Page.SETTINGS);
        assertThatNullPointerException().isThrownBy(() -> navigation.navigate(null));
        assertThat(navigation.current()).isEqualTo(Page.SETTINGS);
    }
}
