package com.jianji.ledger.data

import androidx.room.withTransaction
import com.jianji.ledger.data.local.AppDatabase
import com.jianji.ledger.data.local.CategoryEntity
import com.jianji.ledger.domain.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CategoryRepository(
    private val db: AppDatabase,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    fun observeAll(): Flow<List<Category>> =
        db.categoryDao().observeAll().map { entities -> entities.map { it.toDomain() } }

    suspend fun createCustom(name: String, colorHex: String): CategoryOpResult {
        val existing = db.categoryDao().getAll().map { it.toDomain() }
        CategoryRules.validateName(name, existing)?.let { return CategoryOpResult.Error(it) }
        if (colorHex !in CategoryRules.CUSTOM_COLORS) {
            return CategoryOpResult.Error("请选择有效的分类颜色")
        }
        val sortOrder = (existing.minOfOrNull { it.sortOrder } ?: 0) - 1
        val entity = CategoryEntity(
            builtinKey = null,
            name = name.trim(),
            color = colorHex,
            sortOrder = sortOrder,
            createdAt = now(),
        )
        val id = db.categoryDao().insert(entity)
        return CategoryOpResult.Success(id)
    }

    suspend fun rename(id: Long, newName: String): CategoryOpResult {
        val entity = db.categoryDao().getById(id) ?: return CategoryOpResult.Error("分类不存在")
        val existing = db.categoryDao().getAll().map { it.toDomain() }
        CategoryRules.validateName(newName, existing, excludeId = id)?.let { return CategoryOpResult.Error(it) }
        db.categoryDao().update(entity.copy(name = newName.trim()))
        return CategoryOpResult.Success()
    }

    suspend fun deleteCustom(id: Long): CategoryOpResult = db.withTransaction {
        val entity = db.categoryDao().getById(id) ?: return@withTransaction CategoryOpResult.Error("分类不存在")
        if (entity.builtinKey != null) {
            return@withTransaction CategoryOpResult.Error("内置分类不可删除")
        }
        val other = db.categoryDao().getByBuiltinKey("other")
            ?: return@withTransaction CategoryOpResult.Error("内置分类不可删除")
        db.expenseDao().moveCategory(id, other.id)
        db.categoryRuleDao().deleteByCategory(id)
        db.categoryDao().deleteById(id)
        CategoryOpResult.Success()
    }

    suspend fun reorder(orderedIds: List<Long>) {
        val currentIds = db.categoryDao().getAll().map { it.id }
        val valid = orderedIds.size == currentIds.size &&
            orderedIds.distinct().size == orderedIds.size &&
            orderedIds.toSet() == currentIds.toSet()
        if (!valid) return
        db.withTransaction {
            orderedIds.forEachIndexed { index, id ->
                db.categoryDao().updateSortOrder(id, index)
            }
        }
    }
}

private fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    builtinKey = builtinKey,
    name = name,
    colorHex = color,
    sortOrder = sortOrder,
    createdAt = createdAt,
)
