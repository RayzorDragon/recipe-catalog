// The recipe list, a recipe, and the form that adds and edits one.
plugins {
    id("recipecatalog.app-feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(libs.androidx.navigationeventCompose)
            implementation(libs.reorderable)
            implementation(libs.coil.compose)
        }
        commonTest.dependencies {
            implementation(libs.coil.test)
        }
    }
}
