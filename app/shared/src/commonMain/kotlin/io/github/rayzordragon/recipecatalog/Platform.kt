package io.github.rayzordragon.recipecatalog

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
