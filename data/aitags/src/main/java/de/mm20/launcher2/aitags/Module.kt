package de.mm20.launcher2.aitags

import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val aiTagsModule = module {
    single { AiSecrets(androidContext()) }
    single {
        AiTaggingRunner(
            context = androidContext(),
            appRepository = get(),
            searchableRepository = get(),
            appDatabase = get(),
            settings = get(),
            secrets = get(),
            permissionsManager = get(),
        )
    }
    single<AiTaggingRepository> { AiTaggingRepositoryImpl(get(), get()) }
}
