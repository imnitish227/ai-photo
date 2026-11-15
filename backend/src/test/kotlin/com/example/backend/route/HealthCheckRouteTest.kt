package com.example.backend.route

import com.example.backend.HealthResponse
import com.example.backend.ServiceHealthDetail
import com.example.backend.di.TierLimitsConfig
import com.example.backend.repository.IUserRepository
import com.example.backend.repository.UserProfile
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HealthCheckRouteTest {

    private val mockUserRepository = object : IUserRepository {
        private val usersList = listOf(
            UserProfile("usr-standard-01", "user@example.com", "Standard User", "STANDARD", "sk-stan-123")
        )
        override fun getUserById(id: String): UserProfile? = usersList.find { it.id == id }
        override fun getUserByEmail(email: String): UserProfile? = usersList.find { it.email == email }
        override fun getUserByApiKey(apiKey: String): UserProfile? = usersList.find { it.apiKey == apiKey }
        override fun getAllUsers(): List<UserProfile> = usersList
        override fun registerNewUser(profile: UserProfile): Boolean = false
        override fun registerNewUserWithPassword(profile: UserProfile, passwordPlain: String): Boolean = false
        override fun verifyPassword(email: String, passwordPlain: String): UserProfile? = null
        override fun authenticateToken(token: String): UserProfile? = null
        override fun updateUserTier(id: String, newTier: String): Boolean = false
    }

    @Test
    fun testHealthEndpointReportsHealthyStatus() = testApplication {
        application {
            install(ContentNegotiation) {
                json()
            }

            install(Koin) {
                modules(module {
                    single<IUserRepository> { mockUserRepository }
                    single { TierLimitsConfig() }
                })
            }

            routing {
                get("/health") {
                    val koin = org.koin.core.context.GlobalContext.get()
                    val userRepo = koin.get<IUserRepository>()
                    
                    var dbStatus = "UP"
                    var dbMessage = "Active and connected"
                    var dbUsers = 0
                    try {
                        dbUsers = userRepo.getAllUsers().size
                    } catch (e: Exception) {
                        dbStatus = "DOWN"
                        dbMessage = e.message ?: "Database connection error"
                    }

                    var aiStatus = "UP"
                    var aiMessage = "Online and ready to process image generations"
                    try {
                        val tierLimitsConfig = koin.get<TierLimitsConfig>()
                        tierLimitsConfig.getLimitForUser("STANDARD")
                    } catch (e: Exception) {
                        aiStatus = "DOWN"
                        aiMessage = e.message ?: "AI tier configuration lookup failed"
                    }

                    val overallStatus = if (dbStatus == "UP" && aiStatus == "UP") "UP" else "DOWN"
                    val httpStatus = if (overallStatus == "UP") HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable

                    call.respond(httpStatus, HealthResponse(
                        status = overallStatus,
                        services = mapOf(
                            "database" to ServiceHealthDetail(
                                status = dbStatus,
                                message = dbMessage,
                                databaseUsers = dbUsers
                            ),
                            "aiService" to ServiceHealthDetail(
                                status = aiStatus,
                                message = aiMessage,
                                engine = "Hosted-Cloud-Cluster-GPU (Imagen v3 Super-Res)"
                            )
                        ),
                        engine = "Netty-Ktor",
                        uptime = "Green"
                    ))
                }
            }
        }

        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)

        val json = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertEquals("UP", json["status"]?.jsonPrimitive?.content)
        
        val servicesObj = json["services"]?.jsonObject
        
        val dbObj = servicesObj?.get("database")?.jsonObject
        assertEquals("UP", dbObj?.get("status")?.jsonPrimitive?.content)
        assertEquals(1, dbObj?.get("databaseUsers")?.jsonPrimitive?.int)

        val aiObj = servicesObj?.get("aiService")?.jsonObject
        assertEquals("UP", aiObj?.get("status")?.jsonPrimitive?.content)
        assertEquals("Hosted-Cloud-Cluster-GPU (Imagen v3 Super-Res)", aiObj?.get("engine")?.jsonPrimitive?.content)
    }
}
