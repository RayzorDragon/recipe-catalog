package io.github.rayzordragon.recipecatalog.data.migration

import org.flywaydb.core.api.migration.BaseJavaMigration
import org.flywaydb.core.api.migration.Context
import java.sql.Connection
import java.sql.Types

/**
 * RC-23: turns each MVP recipe's free-form `body` into ingredients, steps,
 * servings, total time and notes ([parseTextRecipe]). The body itself is
 * left alone; V13 renames it to `legacy_body`. Written in Kotlin rather than
 * SQL so the parsing can be unit tested. Like every merged migration, never
 * change it: the NAS database has run it.
 */
@Suppress("ClassName") // Flyway reads the version from the class name.
class V12__StructureTextRecipes : BaseJavaMigration() {
    override fun migrate(context: Context) = structureTextRecipes(context.connection)
}

/**
 * Structures every recipe that has body text but no ingredients and no steps.
 * A recipe that already has either is skipped, so running this again changes
 * nothing. Servings, total time and notes are only filled in where empty, and
 * total time only when the recipe has no prep or cook time either.
 */
internal fun structureTextRecipes(connection: Connection) {
    val recipes = connection.prepareStatement(
        """
        SELECT id, body FROM recipes r
        WHERE btrim(body) <> ''
          AND NOT EXISTS (SELECT 1 FROM recipe_ingredients i WHERE i.recipe_id = r.id)
          AND NOT EXISTS (SELECT 1 FROM recipe_steps s WHERE s.recipe_id = r.id)
        ORDER BY added_order
        """.trimIndent(),
    ).use { select ->
        select.executeQuery().use { rows ->
            buildList { while (rows.next()) add(rows.getString("id") to rows.getString("body")) }
        }
    }

    for ((id, body) in recipes) {
        val parsed = parseTextRecipe(body)
        connection.prepareStatement(
            "INSERT INTO recipe_ingredients (recipe_id, position, name, quantity, unit, note) VALUES (?, ?, ?, ?, ?, ?)",
        ).use { insert ->
            parsed.ingredients.forEachIndexed { position, ingredient ->
                insert.setString(1, id)
                insert.setInt(2, position)
                insert.setString(3, ingredient.name)
                if (ingredient.quantity == null) insert.setNull(4, Types.DOUBLE) else insert.setDouble(4, ingredient.quantity!!)
                insert.setString(5, ingredient.unit)
                insert.setString(6, ingredient.note)
                insert.addBatch()
            }
            insert.executeBatch()
        }
        connection.prepareStatement(
            "INSERT INTO recipe_steps (recipe_id, position, text) VALUES (?, ?, ?)",
        ).use { insert ->
            parsed.steps.forEachIndexed { position, step ->
                insert.setString(1, id)
                insert.setInt(2, position)
                insert.setString(3, step)
                insert.addBatch()
            }
            insert.executeBatch()
        }
        connection.prepareStatement(
            """
            UPDATE recipes SET
                servings      = COALESCE(servings, ?),
                notes         = COALESCE(notes, ?),
                total_minutes = CASE
                    WHEN total_minutes IS NULL AND prep_minutes IS NULL AND cook_minutes IS NULL THEN ?
                    ELSE total_minutes END
            WHERE id = ?
            """.trimIndent(),
        ).use { update ->
            if (parsed.servings == null) update.setNull(1, Types.INTEGER) else update.setInt(1, parsed.servings)
            update.setString(2, parsed.notes)
            if (parsed.totalMinutes == null) update.setNull(3, Types.INTEGER) else update.setInt(3, parsed.totalMinutes)
            update.setString(4, id)
            update.executeUpdate()
        }
    }
}
