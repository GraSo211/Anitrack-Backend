package com.graso.anitrack.anime.model;

import java.util.List;

public record StaffMember(int id, String name, String nativeName, String image, List<String> roles) {
}
