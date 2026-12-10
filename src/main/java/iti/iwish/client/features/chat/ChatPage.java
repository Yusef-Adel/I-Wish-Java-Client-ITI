package iti.iwish.client.features.chat;

import java.util.List;

/** Contract list shape: {"items":[...],"nextAfterId":null}. nextAfterId is null when no more rows exist. */
public record ChatPage<T>(List<T> items, String nextAfterId) {}
