package com.example.backend.repository

import com.example.backend.database.DatabaseFactory
import java.io.File
import kotlin.test.BeforeTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UserRepositoryTest {

    private lateinit var tempDbFile: File
    private lateinit var userRepository: ExposedUserRepository

    @BeforeTest
    fun setUp() {
        // Create an isolated, blank temporary database for this specific test class
        tempDbFile = File.createTempFile("studio_user_test_", ".db")
        DatabaseFactory.init(tempDbFile)
        userRepository = ExposedUserRepository()
    }

    @AfterTest
    fun tearDown() {
        // Delete database to keep the environment sparkling clean
        if (::tempDbFile.isInitialized && tempDbFile.exists()) {
            tempDbFile.delete()
        }
    }

    @Test
    fun testDefaultSeededAccountsExist() {
        // Seeded accounts are automatically initialized if database is empty upon repository load
        val users = userRepository.getAllUsers()
        assertTrue(users.isNotEmpty(), "Database should contain pre-seeded initial accounts")
        
        // Assert standard seed details exist
        val standardUser = userRepository.getUserById("usr-standard-01")
        assertNotNull(standardUser)
        assertEquals("user@example.com", standardUser.email)
        assertEquals("STANDARD", standardUser.tier)
    }

    @Test
    fun testRegisterNewUserSuccessAndRetrieval() {
        val uniqueUser = UserProfile(
            id = "usr-test-99",
            email = "testrunner@example.com",
            name = "Test Runner User",
            tier = "PREMIUM",
            apiKey = "sk-test-unique123"
        )

        val registered = userRepository.registerNewUserWithPassword(uniqueUser, "superSecurePass123")
        assertTrue(registered, "User registration should succeed")

        // Retrieve by multiple lookup patterns
        val retrievedById = userRepository.getUserById("usr-test-99")
        assertNotNull(retrievedById)
        assertEquals("testrunner@example.com", retrievedById.email)
        assertEquals("PREMIUM", retrievedById.tier)

        val retrievedByEmail = userRepository.getUserByEmail("testrunner@example.com")
        assertNotNull(retrievedByEmail)
        assertEquals("usr-test-99", retrievedByEmail.id)

        val retrievedByApiKey = userRepository.getUserByApiKey("sk-test-unique123")
        assertNotNull(retrievedByApiKey)
        assertEquals("usr-test-99", retrievedByApiKey.id)
    }

    @Test
    fun testRegisterDuplicateUserShouldFail() {
        val originalUser = UserProfile(
            id = "usr-dup-01",
            email = "duplicate@example.com",
            name = "Dup Original",
            tier = "STANDARD",
            apiKey = "sk-dup-key"
        )
        assertTrue(userRepository.registerNewUser(originalUser))

        // Duplicate with same email
        val dupEmailUser = UserProfile(
            id = "usr-dup-02",
            email = "duplicate@example.com",
            name = "Dup Mailer",
            tier = "STANDARD",
            apiKey = "sk-anon-key-1"
        )
        assertFalse(userRepository.registerNewUser(dupEmailUser), "System should prevent registering a duplicate email")

        // Duplicate with same id
        val dupIdUser = UserProfile(
            id = "usr-dup-01",
            email = "another@example.com",
            name = "Dup Id",
            tier = "STANDARD",
            apiKey = "sk-anon-key-2"
        )
        assertFalse(userRepository.registerNewUser(dupIdUser), "System should prevent registering a duplicate userId")

        // Duplicate with same apiKey
        val dupKeyUser = UserProfile(
            id = "usr-dup-03",
            email = "another2@example.com",
            name = "Dup Key",
            tier = "STANDARD",
            apiKey = "sk-dup-key"
        )
        assertFalse(userRepository.registerNewUser(dupKeyUser), "System should prevent registering a duplicate API key")
    }

    @Test
    fun testVerifyPasswordWithValidAndInvalidCredentials() {
        val user = UserProfile(
            id = "usr-security-01",
            email = "authuser@example.com",
            name = "Secure User",
            tier = "VIP",
            apiKey = "sk-secure-123"
        )
        assertTrue(userRepository.registerNewUserWithPassword(user, "validPass!"))

        // Correct password validation
        val verifiedUser = userRepository.verifyPassword("authuser@example.com", "validPass!")
        assertNotNull(verifiedUser)
        assertEquals("usr-security-01", verifiedUser.id)

        // Incorrect password validation
        assertNull(userRepository.verifyPassword("authuser@example.com", "wrongPassWrd"))
        assertNull(userRepository.verifyPassword("nonexistent@example.com", "validPass!"))
    }

    @Test
    fun testUpdateUserTier() {
        val user = UserProfile(
            id = "usr-tier-upgradable",
            email = "upgradeable@example.com",
            name = "Upgradable Creator",
            tier = "STANDARD",
            apiKey = "sk-upgrade-456"
        )
        assertTrue(userRepository.registerNewUser(user))

        // Update tier
        val updateOutcome = userRepository.updateUserTier("usr-tier-upgradable", "VIP")
        assertTrue(updateOutcome, "Upgrading user tier should complete successfully")

        val refreshedUser = userRepository.getUserById("usr-tier-upgradable")
        assertNotNull(refreshedUser)
        assertEquals("VIP", refreshedUser.tier)
    }

    @Test
    fun testAuthenticateToken() {
        val user = UserProfile(
            id = "usr-token-auth",
            email = "tokenauth@example.com",
            name = "Token User",
            tier = "STANDARD",
            apiKey = "sk-token-key-789"
        )
        assertTrue(userRepository.registerNewUser(user))

        // Authenticate via bearer api key directly
        val authedUserFromKey = userRepository.authenticateToken("sk-token-key-789")
        assertNotNull(authedUserFromKey)
        assertEquals("usr-token-auth", authedUserFromKey.id)

        // Authenticate via Bearer prefix format
        val authedUserWithBearerPrefix = userRepository.authenticateToken("Bearer sk-token-key-789")
        assertNotNull(authedUserWithBearerPrefix)
        assertEquals("usr-token-auth", authedUserWithBearerPrefix.id)

        // Authenticate via raw userId fallback
        val authedUserFromUserId = userRepository.authenticateToken("usr-token-auth")
        assertNotNull(authedUserFromUserId)
        assertEquals("usr-token-auth", authedUserFromUserId.id)
        
        // Invalid token should return null
        assertNull(userRepository.authenticateToken("invalid-token-or-key"))
    }
}
