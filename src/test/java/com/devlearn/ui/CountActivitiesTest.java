package com.devlearn.ui;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

// Generated from the reference cases, independently of the selected expressions.
class CountActivitiesTest {
    @Test void startingValuesAndBoundaries() {
        var groups = CountActivities.forLesson("math-groups").result();
        assertThat(groups.at(3, 4)).isEqualTo("Seats now: 12\nSeats with one extra row: 16");
        assertThat(groups.at(1, 12)).isEqualTo("Seats now: 12\nSeats with one extra row: 24");
        assertThat(groups.at(24, 1)).isEqualTo("Seats now: 24\nSeats with one extra row: 25");
        assertThat(groups.at(7, 3)).isEqualTo("Seats now: 21\nSeats with one extra row: 24");
        var share = CountActivities.forLesson("math-share").result();
        assertThat(share.at(13, 3)).isEqualTo("Cards per person: 4\nCards left over: 1");
        assertThat(share.at(1, 12)).isEqualTo("Cards per person: 0\nCards left over: 1");
        assertThat(share.at(24, 1)).isEqualTo("Cards per person: 24\nCards left over: 0");
        assertThat(share.at(7, 3)).isEqualTo("Cards per person: 2\nCards left over: 1");
        var ratios = CountActivities.forLesson("math-ratios").result();
        assertThat(ratios.at(6, 9)).isEqualTo("Red to blue: 2/3\nRed to all: 2/5");
        assertThat(ratios.at(1, 12)).isEqualTo("Red to blue: 1/12\nRed to all: 1/13");
        assertThat(ratios.at(24, 1)).isEqualTo("Red to blue: 24\nRed to all: 24/25");
        assertThat(ratios.at(7, 3)).isEqualTo("Red to blue: 7/3\nRed to all: 7/10");
        var rates = CountActivities.forLesson("math-rates").result();
        assertThat(rates.at(15, 6)).isEqualTo("Pages per minute: 5/2\nMinutes per page: 2/5");
        assertThat(rates.at(1, 12)).isEqualTo("Pages per minute: 1/12\nMinutes per page: 12");
        assertThat(rates.at(24, 1)).isEqualTo("Pages per minute: 24\nMinutes per page: 1/24");
        assertThat(rates.at(7, 3)).isEqualTo("Pages per minute: 7/3\nMinutes per page: 3/7");
    }
}
