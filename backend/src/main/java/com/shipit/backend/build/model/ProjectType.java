package com.shipit.backend.build.model;

/**
 * Identifies the detected project layout and packaging mechanism for automated builds.
 */
public enum ProjectType {

    /**
     * Standard Java / Spring Boot application using Maven (pom.xml).
     */
    MAVEN_SPRING_BOOT,

    /**
     * Node.js / Express / MERN backend server using package.json.
     */
    NODE_EXPRESS,

    /**
     * Static Single-Page Application (React / Vite / CRA) built via Node.js and served via Nginx.
     */
    NODE_STATIC_SPA,

    /**
     * Application containing a user-provided Dockerfile in the repository.
     */
    DOCKERFILE_CUSTOM,

    /**
     * Unrecognized or currently unsupported project layout.
     */
    UNKNOWN
}
