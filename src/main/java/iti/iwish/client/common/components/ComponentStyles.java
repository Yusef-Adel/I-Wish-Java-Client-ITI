package iti.iwish.client.common.components;

import java.util.Objects;

/** Shared components carry their own small stylesheet so screens do not have to remember to add it. */
final class ComponentStyles {
    private ComponentStyles() {}

    static String url() {
        return Objects.requireNonNull(ComponentStyles.class.getResource("components.css"), "Missing components.css")
                .toExternalForm();
    }
}
