/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package iti.iwish.client.features.catalog;

/**
 *
 * @author User
 */
import java.util.List;

public record CatalogPage(
        List<CatalogItem> items,
        String nextAfterId
) {
}
