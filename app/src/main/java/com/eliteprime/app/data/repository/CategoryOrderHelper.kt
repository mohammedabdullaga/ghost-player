package com.eliteprime.app.data.repository

import com.eliteprime.app.data.local.entity.Category
import com.eliteprime.app.data.local.entity.CustomGroup
import io.objectbox.BoxStore
import java.util.Collections

enum class CategoryContentType(val dbType: String) {
    LIVE("live"),
    MOVIE("movie"),
    SERIES("series")
}

object CategoryOrderHelper {

    fun pinnedPrefixCount(list: List<Category>): Int {
        var count = 0
        for (cat in list) {
            if (cat.isVirtual && cat.id < 0) count++ else break
        }
        return count
    }

    fun moveSelectedUp(list: List<Category>, selectedIds: Set<Long>): List<Category> {
        if (selectedIds.isEmpty()) return list
        val mutable = list.toMutableList()
        val minMovableIndex = pinnedPrefixCount(mutable)
        val selectedIndices = mutable.indices.filter { mutable[it].id in selectedIds }.sorted()
        for (index in selectedIndices) {
            if (index > minMovableIndex) {
                Collections.swap(mutable, index, index - 1)
            }
        }
        return mutable
    }

    fun moveSelectedDown(list: List<Category>, selectedIds: Set<Long>): List<Category> {
        if (selectedIds.isEmpty()) return list
        val mutable = list.toMutableList()
        val minMovableIndex = pinnedPrefixCount(mutable)
        val selectedIndices = mutable.indices.filter { mutable[it].id in selectedIds }.sortedDescending()
        for (index in selectedIndices) {
            if (index >= minMovableIndex && index < mutable.size - 1) {
                Collections.swap(mutable, index, index + 1)
            }
        }
        return mutable
    }

    fun moveSelectedToTop(list: List<Category>, selectedIds: Set<Long>): List<Category> {
        if (selectedIds.isEmpty()) return list
        val mutable = list.toMutableList()
        val minMovableIndex = pinnedPrefixCount(mutable)
        val selectedItems = mutable.filter { it.id in selectedIds }
        mutable.removeAll { it.id in selectedIds }
        mutable.addAll(minMovableIndex.coerceAtMost(mutable.size), selectedItems)
        return mutable
    }

    fun moveSelectedToBottom(list: List<Category>, selectedIds: Set<Long>): List<Category> {
        if (selectedIds.isEmpty()) return list
        val mutable = list.toMutableList()
        val selectedItems = mutable.filter { it.id in selectedIds }
        mutable.removeAll { it.id in selectedIds }
        mutable.addAll(selectedItems)
        return mutable
    }

    fun toggleHideSelected(list: List<Category>, selectedIds: Set<Long>): List<Category> {
        if (selectedIds.isEmpty()) return list
        return list.map { cat ->
            if (cat.id in selectedIds && !cat.isVirtual && cat.id in 1 until 1000000) {
                cat.copy(isHidden = !cat.isHidden)
            } else cat
        }
    }

    fun toggleSingleHidden(list: List<Category>, category: Category): List<Category> {
        if (category.isVirtual || category.id <= 0 || category.id >= 1000000) return list
        val mutable = list.toMutableList()
        val index = mutable.indexOfFirst { it.id == category.id }
        if (index >= 0) {
            val item = mutable[index]
            mutable[index] = item.copy(isHidden = !item.isHidden)
        }
        return mutable
    }

    fun saveCategoryLists(boxStore: BoxStore, lists: List<List<Category>>) {
        val categoryBox = boxStore.boxFor(Category::class.java)
        val customGroupBox = boxStore.boxFor(CustomGroup::class.java)
        boxStore.runInTx {
            for (list in lists) {
                list.forEachIndexed { index, cat ->
                    if (cat.id >= 1000000) {
                        val cg = customGroupBox.get(cat.id - 1000000)
                        if (cg != null) {
                            cg.groupOrder = index
                            customGroupBox.put(cg)
                        }
                    } else if (!cat.isVirtual && cat.id > 0) {
                        val existing = categoryBox.get(cat.id)
                        if (existing != null) {
                            existing.order = index
                            existing.isHidden = cat.isHidden
                            categoryBox.put(existing)
                        } else {
                            cat.order = index
                            categoryBox.put(cat)
                        }
                    }
                }
            }
        }
    }
}
