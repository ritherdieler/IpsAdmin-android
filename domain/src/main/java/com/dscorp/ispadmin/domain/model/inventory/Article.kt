package com.dscorp.ispadmin.domain.model.inventory

/** How the warehouse tracks an article: one by one by serial, or by quantity. */
enum class Tracking {
    SERIAL, QUANTITY, UNKNOWN;

    companion object {
        fun from(raw: String?): Tracking = entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

enum class ArticleUnit {
    UNIT, METER, UNKNOWN;

    companion object {
        fun from(raw: String?): ArticleUnit = entries.firstOrNull { it.name == raw } ?: UNKNOWN
    }
}

/** Catalog article. Cost and stock value are never mapped: technicians must not see them. */
data class Article(
    val id: Long,
    val name: String,
    val category: String?,
    val tracking: Tracking,
    val unit: ArticleUnit,
    val brand: String?,
    val model: String?,
    val suggestedPerInstall: java.math.BigDecimal?,
    val active: Boolean,
)
