/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package iti.iwish.client.features.catalog;

/**
 *
 * @author User
 */
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import iti.iwish.client.common.http.ApiClient;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class CatalogApi {

    private final ApiClient apiClient;
    private final Gson gson = new Gson();

    public CatalogApi(ApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public CompletableFuture<CatalogPage> getCatalog(
            String serverUrl,
            String afterId,
            int limit
    ) {

        if (limit < 1 || limit > 100) {
            throw new IllegalArgumentException(
                    "Limit must be between 1 and 100."
            );
        }

        StringBuilder path =
                new StringBuilder("/api/catalog?limit=")
                        .append(limit);

        if (afterId != null) {
            if (!afterId.matches("[0-9]{1,19}")) {
                throw new IllegalArgumentException(
                        "Invalid catalog cursor."
                );
            }

            path.append("&afterId=").append(afterId);
        }

        return apiClient.request(
                serverUrl,
                path.toString(),
                "GET",
                null,
                null,
                null
        ).thenApply(response -> {

            if (response.statusCode() != 200) {
                throw createException(
                        response.statusCode(),
                        response.body()
                );
            }

            CatalogPage page = gson.fromJson(
                    response.body(),
                    CatalogPage.class
            );

            if (page == null || page.items() == null) {
                throw new CompletionException(
                        new IllegalStateException(
                                "Invalid catalog response."
                        )
                );
            }

            return page;
        });
    }

    public CompletableFuture<CatalogItem> getCatalogItem(
            String serverUrl,
            String id
    ) {

        if (id == null || !id.matches("[1-9][0-9]{0,18}")) {
            throw new IllegalArgumentException(
                    "Invalid catalog item ID."
            );
        }

        return apiClient.request(
                serverUrl,
                "/api/catalog/" + id,
                "GET",
                null,
                null,
                null
        ).thenApply(response -> {

            if (response.statusCode() != 200) {
                throw createException(
                        response.statusCode(),
                        response.body()
                );
            }

            return gson.fromJson(
                    response.body(),
                    CatalogItem.class
            );
        });
    }

    private CatalogApiException createException(
            int statusCode,
            String responseBody
    ) {

        try {
            JsonObject error = JsonParser
                    .parseString(responseBody)
                    .getAsJsonObject()
                    .getAsJsonObject("error");

            return new CatalogApiException(
                    statusCode,
                    error.get("code").getAsString(),
                    error.get("message").getAsString()
            );

        } catch (RuntimeException exception) {

            return new CatalogApiException(
                    statusCode,
                    "UNKNOWN_ERROR",
                    "The catalog request failed."
            );
        }
    }
}