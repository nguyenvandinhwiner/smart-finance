package vn.smartfinance.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import vn.smartfinance.data.local.entity.CategoryEntity

@Dao
interface CategoryDao {
    @Query(
        """
        SELECT * FROM categories
        WHERE profileId = :profileId AND (:includeHidden OR hidden = 0)
        ORDER BY parentId IS NOT NULL, sortOrder, name
        """,
    )
    fun observeByProfile(profileId: Long, includeHidden: Boolean): Flow<List<CategoryEntity>>

    /** Mọi danh mục kể cả ẩn; nhóm cha đứng trước để ưu tiên khớp danh mục con khi trùng tên. */
    @Query("SELECT * FROM categories WHERE profileId = :profileId ORDER BY parentId IS NULL, sortOrder")
    suspend fun getByProfile(profileId: Long): List<CategoryEntity>

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity): Int

    @Query("UPDATE categories SET hidden = :hidden WHERE id = :categoryId AND profileId = :profileId")
    suspend fun setHidden(profileId: Long, categoryId: Long, hidden: Boolean): Int
}
