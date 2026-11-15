package com.example.backend.di

import com.example.backend.database.DatabaseFactory
import com.example.backend.repository.ExposedUserRepository
import com.example.backend.repository.IUserRepository
import com.example.backend.storage.ExposedUsageLimitStorage
import com.example.backend.storage.IUsageLimitStorage
import org.koin.dsl.module
import java.io.File

/**
 * Tier configurations defining daily usage thresholds.
 */
class TierLimitsConfig {
    val tierLimits: Map<String, Int> = mapOf(
        "STANDARD" to 5,     // 5 images per day
        "PREMIUM" to 100,    // 100 images per day
        "VIP" to 1000000     // Unlimited style allotment for administrator
    )

    fun getLimitForUser(tier: String): Int {
        return tierLimits[tier.uppercase()] ?: 5
    }
}

/**
 * Central Koin dependency injection module logic.
 */
val appModule = module {
    // 1. Data directory configuration
    single {
        val rootDir = File(System.getProperty("user.dir") ?: ".")
        val dataDir = File(rootDir, "backend-data")
        if (!dataDir.exists()) {
            dataDir.mkdirs()
        }
        dataDir
    }

    // 2. Database factory lifecycle setup
    single {
        val dataDir: File = get()
        val dbFile = File(dataDir, "studio_backend.db")
        DatabaseFactory.init(dbFile)
        DatabaseFactory
    }

    // 3. User limit storage binding
    single<IUsageLimitStorage> {
        get<DatabaseFactory>() // ensures initialized
        ExposedUsageLimitStorage()
    }

    // 4. User details repository binding
    single<IUserRepository> {
        get<DatabaseFactory>() // ensures initialized
        ExposedUserRepository()
    }

    // 5. Tier limits config dependency
    single {
        TierLimitsConfig()
    }

    // 6. JWT support service
    single {
        com.example.backend.security.JwtService()
    }

    // 6b. Google OAuth support service
    single {
        com.example.backend.security.GoogleAuthService()
    }

    // 7. Error tracking repositories and services
    single<com.example.backend.repository.IErrorLoggingRepository> {
        get<DatabaseFactory>() // ensures initialized
        com.example.backend.repository.ExposedErrorLoggingRepository()
    }

    single<com.example.backend.service.IErrorLoggingService> {
        com.example.backend.service.ErrorLoggingService(get())
    }

    // 8. Visual metrics tracker singleton
    single<com.example.backend.service.IMetricsService> {
        com.example.backend.service.MetricsService()
    }

    // 9. Premium deep-nest background removal service
    single<com.example.backend.service.IBackgroundRemoverService> {
        com.example.backend.service.BackgroundRemoverService()
    }

    // 10. Intelligent 2x super-resolution upscaling service
    single<com.example.backend.service.IImageEnhancerService> {
        com.example.backend.service.ImageEnhancerService()
    }
}

/**
 * Backward compatibility class representing the deprecated ServiceLocator format,
 * delegate queries to Koin dynamic engine so no consumer code is broken!
 */
object ServiceLocator {
    
    fun getContainer(): AppContainerBridge {
        return AppContainerBridge()
    }
}

class AppContainerBridge {
    private val koin = org.koin.core.context.GlobalContext.get()
    
    val userRepository: IUserRepository
        get() = koin.get()
        
    val usageLimitStorage: IUsageLimitStorage
        get() = koin.get()
        
    val tierLimitsConfig: TierLimitsConfig
        get() = koin.get()

    fun getLimitForUser(tier: String): Int {
        return tierLimitsConfig.getLimitForUser(tier)
    }
}
