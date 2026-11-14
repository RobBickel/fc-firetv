pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "fc-firetv"
include(":app")
// Local development: substitute the published com.firechannel:* packages with the sibling checkout.
// Remove once fc-kotlin-core publishes to GitHub Packages; the dependency coordinates don't change.
if (file("../fc-kotlin-core").exists()) includeBuild("../fc-kotlin-core")
