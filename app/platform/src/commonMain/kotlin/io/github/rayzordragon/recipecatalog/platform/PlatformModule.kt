package io.github.rayzordragon.recipecatalog.platform

import org.koin.core.module.Module
import org.koin.dsl.module

/** The services each platform's entry point passes in (ADR 1, ADR 4). */
fun platformModule(
    authService: AuthService,
    languageNames: LanguageNames,
    appLanguage: AppLanguage,
    numberFormat: NumberFormat,
    push: PushNotifications,
    shareService: ShareService,
): Module = module {
    single { authService }
    single { languageNames }
    single { appLanguage }
    single { numberFormat }
    single { push }
    single { shareService }
}
