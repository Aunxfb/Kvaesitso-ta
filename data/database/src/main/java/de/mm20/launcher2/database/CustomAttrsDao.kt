package de.mm20.launcher2.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Transaction
import de.mm20.launcher2.database.entities.CustomAttributeEntity
import de.mm20.launcher2.database.entities.CustomAttributeSource
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomAttrsDao {
    @Query("SELECT * FROM CustomAttributes WHERE type = :type AND `key` = :key LIMIT 1")
    fun getCustomAttribute(key: String, type: String) : Flow<CustomAttributeEntity?>

    @Query("DELETE FROM CustomAttributes WHERE type = :type AND `key` = :key")
    fun clearCustomAttribute(key: String, type: String)

    @Insert
    fun setCustomAttribute(entity: CustomAttributeEntity)

    @Insert
    suspend fun insertCustomAttributes(entities: List<CustomAttributeEntity>)

    @Query("SELECT * FROM CustomAttributes WHERE type = :type AND `key` IN (:keys)")
    fun getCustomAttributes(keys: List<String>, type: String) : Flow<List<CustomAttributeEntity>>

    @Query("SELECT DISTINCT `key` FROM CustomAttributes WHERE (type = 'label' OR type = 'tag') AND value LIKE :query")
    fun search(query: String): Flow<List<String>>

    @Transaction
    suspend fun setTags(key: String, tags: List<CustomAttributeEntity>) {
        clearCustomAttribute(key, "tag")
        insertCustomAttributes(tags)
    }

    @Query("SELECT DISTINCT value FROM CustomAttributes WHERE type = 'tag' AND value LIKE :like ORDER BY value")
    fun getAllTagsLike(like: String): Flow<List<String>>

    @Query("SELECT DISTINCT value FROM CustomAttributes WHERE type = 'tag' ORDER BY value")
    fun getAllTags(): Flow<List<String>>

    @Query("SELECT `key` FROM CustomAttributes WHERE type = 'tag' AND value = :tag")
    fun getItemsWithTag(tag: String): Flow<List<String>>

    @Query("SELECT * FROM CustomAttributes WHERE type = 'tag' AND source = :source")
    fun getTagsBySource(source: String): Flow<List<CustomAttributeEntity>>

    @Query("SELECT DISTINCT `key` FROM CustomAttributes WHERE type = 'tag'")
    fun getAllTaggedKeys(): Flow<List<String>>

    @Transaction
    suspend fun setItemsWithTag(tag: String, items: List<String>) {
        deleteTag(tag)
        insertCustomAttributes(items.map { CustomAttributeEntity(it, "tag", tag) })
    }

    @Transaction
    suspend fun addTag(key: String, tag: String) {
        removeTag(key, tag)
        insertTag(key, tag)
    }

    @Query("DELETE FROM CustomAttributes WHERE type = 'tag' AND `key` = :key AND value = :tag")
    suspend fun removeTag(key: String, tag: String)

    @Query("INSERT INTO CustomAttributes (`key`, value, type) VALUES (:key, :tag, 'tag')")
    suspend fun insertTag(key: String, tag: String)

    @Query("UPDATE CustomAttributes SET value = :newName WHERE value = :oldName AND type = 'tag'")
    suspend fun renameTag(oldName: String, newName: String)

    @Query("DELETE FROM CustomAttributes WHERE type = 'tag' AND value = :tag")
    suspend fun deleteTag(tag: String)

    @Query("SELECT COUNT(*) FROM CustomAttributes WHERE type = 'tag' AND `key` = :key AND value = :tag")
    suspend fun countTag(key: String, tag: String): Int

    @Query("INSERT INTO CustomAttributes (`key`, value, type, source) VALUES (:key, :tag, 'tag', :source)")
    suspend fun insertTagWithSource(key: String, tag: String, source: String)

    @Transaction
    suspend fun addTagIfAbsent(key: String, tag: String, source: String) {
        if (countTag(key, tag) == 0) {
            insertTagWithSource(key, tag, source)
        }
    }

    @Query("DELETE FROM CustomAttributes WHERE type = 'tag' AND `key` = :key")
    suspend fun deleteTagsForKey(key: String)

    @Transaction
    suspend fun replaceTags(key: String, tags: List<String>, source: String) {
        deleteTagsForKey(key)
        for (tag in tags) {
            insertTagWithSource(key, tag, source)
        }
    }

    @Query("DELETE FROM CustomAttributes WHERE type = 'tag' AND source = :source")
    suspend fun deleteTagsBySource(source: String)

    @Query("SELECT DISTINCT `key` FROM CustomAttributes WHERE type = 'auth'")
    fun getAuthRequiredKeys(): Flow<List<String>>

    @Query("DELETE FROM CustomAttributes WHERE type = 'auth' AND `key` = :key")
    suspend fun clearAuthRequired(key: String)

    @Query("INSERT INTO CustomAttributes (`key`, value, type) VALUES (:key, '1', 'auth')")
    suspend fun setAuthRequired(key: String)

}