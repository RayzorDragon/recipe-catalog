package io.github.rayzordragon.recipecatalog

/**
 * The three MVP recipes as the V2 migration seeds them. Tests compare the
 * database against this copy, so the seed can't drift unnoticed.
 */
val sampleRecipes: List<Recipe> = listOf(
    Recipe(
        id = "buttermilk-pancakes",
        title = "Buttermilk Pancakes",
        body = """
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
    ),
    Recipe(
        id = "tomato-basil-pasta",
        title = "Tomato Basil Pasta",
        body = """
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
    ),
    Recipe(
        id = "chicken-vegetable-soup",
        title = "Chicken Vegetable Soup",
        body = """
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
    ),
)
