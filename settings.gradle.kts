pluginManagement {
    repositories {
        gradlePluginPortal()
        // The modl plugin depends on IA's module-signer, which only lives here.
        maven { url = uri("https://nexus.inductiveautomation.com/repository/public/") }
    }
}

rootProject.name = "ignition-password-tools-module"

include(":common", ":client", ":gateway")
