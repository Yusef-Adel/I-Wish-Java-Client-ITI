/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package iti.iwish.client.features.catalog;

/**
 *
 * @author User
 */
public class CatalogApiException extends RuntimeException {

    private final int statusCode;
    private final String errorCode;

    public CatalogApiException(
            int statusCode,
            String errorCode,
            String message
    ) {
        super(message);
        this.statusCode = statusCode;
        this.errorCode = errorCode;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}