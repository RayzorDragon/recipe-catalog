package io.github.rayzordragon.recipecatalog

/**
 * What the paths of version 1 of the server's API start with (RC-111), as in
 * `/api/v1/recipes`. A change that would break installed apps gets a new
 * version next to this one. `/` and `/health` have no version.
 */
const val API_V1_PATH = "/api/v1"
