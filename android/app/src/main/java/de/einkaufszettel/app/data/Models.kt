package de.einkaufszettel.app.data

import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: Long,
    val username: String,
    val displayName: String,
    val isAdmin: Boolean = false,
)

@Serializable
data class Member(
    val id: Long,
    val username: String,
    val displayName: String,
    val isOwner: Boolean = false,
)

@Serializable
data class AuthResponse(val token: String, val user: User)

@Serializable
data class ServerConfig(
    val instanceName: String = "Einkaufszettel",
    val registrationOpen: Boolean = true,
    val version: String = "",
)

@Serializable
data class ShoppingList(
    val id: Long,
    val name: String,
    val ownerId: Long,
    val isOwner: Boolean,
    val openCount: Int = 0,
    val members: List<Member> = emptyList(),
    val updatedAt: String = "",
    val items: List<Item> = emptyList(),
)

@Serializable
data class Item(
    val id: Long,
    val listId: Long,
    val name: String,
    val spec: String = "",
    val checked: Boolean = false,
    val createdAt: String = "",
    val checkedAt: String? = null,
)

@Serializable
data class ListRef(val id: Long, val name: String)

@Serializable
data class PersonRef(val id: Long, val username: String, val displayName: String)

@Serializable
data class Invitation(
    val id: Long,
    val createdAt: String,
    val list: ListRef,
    val inviter: PersonRef,
)

@Serializable
data class PendingInvitation(
    val id: Long,
    val createdAt: String = "",
    val invitee: PersonRef,
)

@Serializable
data class LiveEvent(val type: String, val listId: Long? = null)

/** Firebase-Zugangsdaten vom eigenen Server, damit nichts davon fest in der App steht. */
@Serializable
data class PushConfig(
    val enabled: Boolean = false,
    val projectId: String = "",
    val senderId: String = "",
    val appId: String = "",
    val apiKey: String = "",
)

@Serializable
data class AppRelease(
    val enabled: Boolean = false,
    val available: Boolean = false,
    val version: String? = null,
    val notes: String? = null,
    val size: Long = 0,
)
