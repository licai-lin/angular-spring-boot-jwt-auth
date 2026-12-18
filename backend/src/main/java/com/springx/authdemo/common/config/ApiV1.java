package com.springx.authdemo.common.config;

public final class ApiV1 {

    public static final String VERSION = ApiVersions.V1;
    public static final String BASE_PATH = "/api/" + VERSION;
    public static final String AUTH = BASE_PATH + "/auth";
    public static final String LOGIN = AUTH + "/login";
    public static final String ME = BASE_PATH + "/users/me";

    private ApiV1() {
    }
}
