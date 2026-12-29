package com.devlearn.controller;

import java.util.Objects;
import java.util.function.Consumer;

public final class NavigationController {
    private Page current = Page.DASHBOARD;
    private Consumer<Page> onChange = page -> {};

    public Page current() {
        return current;
    }

    public void navigate(Page destination) {
        Objects.requireNonNull(destination, "destination");
        if (destination != current) {
            current = destination;
            onChange.accept(current);
        }
    }

    public void setOnChange(Consumer<Page> listener) {
        onChange = Objects.requireNonNull(listener, "listener");
    }
}
