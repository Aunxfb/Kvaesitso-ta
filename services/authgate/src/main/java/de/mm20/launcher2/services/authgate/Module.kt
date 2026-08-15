package de.mm20.launcher2.services.authgate

import de.mm20.launcher2.data.customattrs.CustomAttributesRepository
import de.mm20.launcher2.preferences.ui.AuthGateSettings
import de.mm20.launcher2.services.authgate.impl.AuthGateServiceImpl
import org.koin.dsl.module

val authGateModule = module {
    single<AuthGateService> {
        val customAttributesRepository = get<CustomAttributesRepository>()
        AuthGateServiceImpl(
            sessionTimeout = get<AuthGateSettings>().sessionTimeout,
            gateLaunchEnabled = get<AuthGateSettings>().gateLaunchEnabled,
            authRequiredKeys = customAttributesRepository.getAuthRequiredKeys(),
            setAuthRequiredAction = customAttributesRepository::setAuthRequired,
        )
    }
}
