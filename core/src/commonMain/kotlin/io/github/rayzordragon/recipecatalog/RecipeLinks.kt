package io.github.rayzordragon.recipecatalog

/** What the path of a shared recipe's web page starts with (RC-44), as in `/r/buttermilk-pancakes`. Never change it: links people have sent use it. */
const val SHARED_RECIPE_PATH = "/r"

/** The link to share for the recipe with this [recipeId]. [baseUrl] is where the web pages are, such as `https://recipes.example.com`. */
fun recipeLink(baseUrl: String, recipeId: String): String = "${baseUrl.trimEnd('/')}$SHARED_RECIPE_PATH/$recipeId"
