package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "workshops",
    indices = [Index(value = ["canonicalName"], unique = true)]
)
data class WorkshopEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val canonicalName: String,
    val folderName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val notes: String = ""
)

@Entity(
    tableName = "workshop_aliases",
    foreignKeys = [
        ForeignKey(
            entity = WorkshopEntity::class,
            parentColumns = ["id"],
            childColumns = ["workshopId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["workshopId"]),
        Index(value = ["normalizedAlias"], unique = true)
    ]
)
data class WorkshopAliasEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workshopId: Long,
    val aliasText: String,
    val normalizedAlias: String
)

@Entity(
    tableName = "ledger_pages",
    foreignKeys = [
        ForeignKey(
            entity = WorkshopEntity::class,
            parentColumns = ["id"],
            childColumns = ["workshopId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["workshopId"])]
)
data class LedgerPageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workshopId: Long,
    val extractedWorkshopRaw: String,
    val workshopConfidence: Int,
    val pageDate: String,
    val dateConfidence: Int,
    val originalImagePath: String,
    val enhancedImagePath: String,
    val archivedFileName: String,
    val needsReview: Boolean,
    val isPlaceholderAi: Boolean = true,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ledger_entries",
    foreignKeys = [
        ForeignKey(
            entity = LedgerPageEntity::class,
            parentColumns = ["id"],
            childColumns = ["pageId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = WorkshopEntity::class,
            parentColumns = ["id"],
            childColumns = ["workshopId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["pageId"]),
        Index(value = ["workshopId"])
    ]
)
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pageId: Long,
    val workshopId: Long,
    val rowIndex: Int,
    val itemDescription: String,
    val itemConfidence: Int,
    val quantity: String,
    val quantityConfidence: Int,
    val unitPrice: Double,
    val totalAmount: Double,
    val amountConfidence: Int,
    val currency: String = "ر.س",
    val entryDate: String,
    val dateConfidence: Int,
    val needsReview: Boolean,
    val reviewNote: String = "",
    val isManuallyVerified: Boolean = false
)
