package iti.iwish.client.features.profile;

public record Profile(String id, String username, String email, String displayName, String phone,
                      String birthDate, boolean hasPhoto, long wishCount, long friendCount,
                      long giftsChippedInCount) {}
