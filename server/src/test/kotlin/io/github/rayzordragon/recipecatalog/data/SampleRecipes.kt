package io.github.rayzordragon.recipecatalog.data

import io.github.rayzordragon.recipecatalog.Ingredient
import io.github.rayzordragon.recipecatalog.Recipe

/**
 * The three MVP recipes as the migrations leave them: V2 seeds their text,
 * V12 (RC-23) turns it into ingredients, steps, servings and total time.
 * Tests compare the database against this copy, so neither can drift
 * unnoticed.
 */
val sampleRecipes: List<Recipe> = listOf(
    Recipe(
        id = "buttermilk-pancakes",
        title = "Buttermilk Pancakes",
        ingredients = listOf(
            Ingredient("all-purpose flour", quantity = 2.0, unit = "cup"),
            Ingredient("sugar", quantity = 2.0, unit = "tbsp"),
            Ingredient("baking powder", quantity = 2.0, unit = "tsp"),
            Ingredient("baking soda", quantity = 0.5, unit = "tsp"),
            Ingredient("salt", quantity = 0.5, unit = "tsp"),
            Ingredient("buttermilk", quantity = 2.0, unit = "cup"),
            Ingredient("eggs", quantity = 2.0),
            Ingredient("melted butter", quantity = 3.0, unit = "tbsp", note = "plus more for the pan"),
        ),
        steps = listOf(
            "Whisk the flour, sugar, baking powder, baking soda and salt in a large bowl.",
            "In another bowl, whisk the buttermilk, eggs and melted butter.",
            "Pour the wet ingredients into the dry ones and stir until just combined. A few lumps are fine.",
            "Heat a buttered pan over medium heat. Pour 1/4 cup of batter per pancake.",
            "Flip when bubbles form on top, about 2 minutes, then cook 1 more minute.",
        ),
        servings = 4,
        totalMinutes = 25,
    ),
    Recipe(
        id = "tomato-basil-pasta",
        title = "Tomato Basil Pasta",
        ingredients = listOf(
            Ingredient("spaghetti", quantity = 400.0, unit = "g"),
            Ingredient("olive oil", quantity = 3.0, unit = "tbsp"),
            Ingredient("garlic cloves", quantity = 4.0, note = "sliced"),
            Ingredient("canned whole tomatoes", quantity = 800.0, unit = "g"),
            Ingredient("salt", quantity = 1.0, unit = "tsp"),
            Ingredient("A handful of fresh basil leaves"),
            Ingredient("Grated parmesan, to serve"),
        ),
        steps = listOf(
            "Cook the spaghetti in well-salted boiling water until al dente. Save 1/2 cup of the pasta water.",
            "Meanwhile, warm the olive oil in a large pan and cook the garlic until fragrant, about 1 minute.",
            "Add the tomatoes and salt. Crush the tomatoes with a spoon and simmer for 15 minutes.",
            "Toss the drained pasta into the sauce, adding pasta water to loosen it.",
            "Tear in the basil and serve with parmesan.",
        ),
        servings = 4,
        totalMinutes = 30,
    ),
    Recipe(
        id = "chicken-vegetable-soup",
        title = "Chicken Vegetable Soup",
        ingredients = listOf(
            Ingredient("olive oil", quantity = 2.0, unit = "tbsp"),
            Ingredient("onion", quantity = 1.0, note = "diced"),
            Ingredient("carrots", quantity = 2.0, note = "diced"),
            Ingredient("celery stalks", quantity = 2.0, note = "diced"),
            Ingredient("garlic cloves", quantity = 2.0, note = "minced"),
            Ingredient("chicken stock", quantity = 1.5, unit = "l"),
            Ingredient("chicken breasts", quantity = 2.0),
            Ingredient("small pasta or rice", quantity = 1.0, unit = "cup"),
            Ingredient("Salt, pepper and fresh parsley"),
        ),
        steps = listOf(
            "Warm the olive oil in a large pot and cook the onion, carrots and celery for 8 minutes.",
            "Add the garlic and cook 1 minute more.",
            "Pour in the stock, add the chicken and simmer for 20 minutes.",
            "Lift out the chicken, shred it with two forks and return it to the pot.",
            "Add the pasta or rice and cook until tender. Season and finish with parsley.",
        ),
        servings = 6,
        totalMinutes = 45,
    ),
)

/**
 * The MVP recipes' original text, by id, exactly as V2 seeds it. V13 keeps it
 * in the `legacy_body` column (RC-23).
 */
val sampleRecipeTexts: Map<String, String> = mapOf(
    "buttermilk-pancakes" to """
        Serves 4. Takes about 25 minutes.

        Ingredients:
        - 2 cups all-purpose flour
        - 2 tbsp sugar
        - 2 tsp baking powder
        - 1/2 tsp baking soda
        - 1/2 tsp salt
        - 2 cups buttermilk
        - 2 eggs
        - 3 tbsp melted butter, plus more for the pan

        Steps:
        1. Whisk the flour, sugar, baking powder, baking soda and salt in a large bowl.
        2. In another bowl, whisk the buttermilk, eggs and melted butter.
        3. Pour the wet ingredients into the dry ones and stir until just combined. A few lumps are fine.
        4. Heat a buttered pan over medium heat. Pour 1/4 cup of batter per pancake.
        5. Flip when bubbles form on top, about 2 minutes, then cook 1 more minute.
    """.trimIndent(),
    "tomato-basil-pasta" to """
        Serves 4. Takes about 30 minutes.

        Ingredients:
        - 400 g spaghetti
        - 3 tbsp olive oil
        - 4 garlic cloves, sliced
        - 800 g canned whole tomatoes
        - 1 tsp salt
        - A handful of fresh basil leaves
        - Grated parmesan, to serve

        Steps:
        1. Cook the spaghetti in well-salted boiling water until al dente. Save 1/2 cup of the pasta water.
        2. Meanwhile, warm the olive oil in a large pan and cook the garlic until fragrant, about 1 minute.
        3. Add the tomatoes and salt. Crush the tomatoes with a spoon and simmer for 15 minutes.
        4. Toss the drained pasta into the sauce, adding pasta water to loosen it.
        5. Tear in the basil and serve with parmesan.
    """.trimIndent(),
    "chicken-vegetable-soup" to """
        Serves 6. Takes about 45 minutes.

        Ingredients:
        - 2 tbsp olive oil
        - 1 onion, diced
        - 2 carrots, diced
        - 2 celery stalks, diced
        - 2 garlic cloves, minced
        - 1.5 liters chicken stock
        - 2 chicken breasts
        - 1 cup small pasta or rice
        - Salt, pepper and fresh parsley

        Steps:
        1. Warm the olive oil in a large pot and cook the onion, carrots and celery for 8 minutes.
        2. Add the garlic and cook 1 minute more.
        3. Pour in the stock, add the chicken and simmer for 20 minutes.
        4. Lift out the chicken, shred it with two forks and return it to the pot.
        5. Add the pasta or rice and cook until tender. Season and finish with parsley.
    """.trimIndent(),
)
