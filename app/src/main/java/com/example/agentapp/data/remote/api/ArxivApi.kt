package com.example.agentapp.data.remote.api

import android.util.Log
import org.simpleframework.xml.Element
import org.simpleframework.xml.ElementList
import org.simpleframework.xml.Root
import retrofit2.http.GET
import retrofit2.http.Query

private const val TAG = "ArxivApi"

/**
 * arXiv API 接口
 * 官方文档: http://export.arxiv.org/api/help
 */
interface ArxivApi {

    /**
     * 搜索论文
     */
    @GET("search")
    suspend fun search(
        @Query("search_query") searchQuery: String,
        @Query("start") start: Int = 0,
        @Query("max_results") maxResults: Int = 10,
        @Query("sortBy") sortBy: String = "relevance",
        @Query("sortOrder") sortOrder: String = "descending"
    ): ArxivSearchResponse

    companion object {
        // 注意：baseUrl 必须以 / 结尾
        const val BASE_URL = "http://export.arxiv.org/api/"

        /**
         * 构建搜索查询字符串
         */
        fun buildSearchQuery(keyword: String): String {
            val query = "all:${keyword.trim()}"
            Log.d(TAG, "Built search query: $query")
            return query
        }
    }
}

/**
 * arXiv搜索响应
 */
@Root(name = "feed", strict = false)
data class ArxivSearchResponse(
    @field:Element(name = "opensearch:totalResults")
    @param:Element(name = "opensearch:totalResults")
    val totalResults: Int = 0,
    
    @field:Element(name = "opensearch:startIndex")
    @param:Element(name = "opensearch:startIndex")
    val startIndex: Int = 0,
    
    @field:Element(name = "opensearch:itemsPerPage")
    @param:Element(name = "opensearch:itemsPerPage")
    val itemsPerPage: Int = 0,
    
    @field:ElementList(inline = true, required = false)
    @param:ElementList(inline = true, required = false)
    val entries: List<ArxivEntry>? = null
) {
    init {
        Log.d(TAG, "ArxivSearchResponse created: totalResults=$totalResults, entries count=${entries?.size ?: 0}")
    }
}

/**
 * arXiv论文条目
 */
@Root(name = "entry", strict = false)
data class ArxivEntry(
    @field:Element(name = "id")
    @param:Element(name = "id")
    val id: String = "",
    
    @field:Element(name = "published", required = false)
    @param:Element(name = "published", required = false)
    val published: String = "",
    
    @field:Element(name = "title", required = false)
    @param:Element(name = "title", required = false)
    val title: String = "",
    
    @field:Element(name = "summary", required = false)
    @param:Element(name = "summary", required = false)
    val summary: String = "",
    
    @field:ElementList(inline = true, required = false)
    @param:ElementList(inline = true, required = false)
    val authors: List<ArxivAuthor>? = null,
    
    @field:ElementList(inline = true, required = false)
    @param:ElementList(inline = true, required = false)
    val categories: List<ArxivCategory>? = null,
    
    @field:ElementList(inline = true, required = false)
    @param:ElementList(inline = true, required = false)
    val links: List<ArxivLink>? = null
) {
    val arxivId: String
        get() = id.removePrefix("http://arxiv.org/abs/").trim()

    val pdfUrl: String?
        get() = links?.find { it.title == "pdf" }?.href
            ?: links?.find { it.href?.endsWith(".pdf") == true }?.href

    val cleanedTitle: String
        get() = title.replace("\n", " ").trim()

    val cleanedSummary: String
        get() = summary.replace("\n", " ").trim()
}

/**
 * arXiv作者
 */
@Root(name = "author", strict = false)
data class ArxivAuthor(
    @field:Element(name = "name", required = false)
    @param:Element(name = "name", required = false)
    val name: String = ""
)

/**
 * arXiv类别
 */
@Root(name = "category", strict = false)
data class ArxivCategory(
    @field:Element(name = "term", required = false)
    @param:Element(name = "term", required = false)
    val term: String = ""
)

/**
 * arXiv链接
 */
@Root(name = "link", strict = false)
data class ArxivLink(
    @field:Element(name = "href", required = false)
    @param:Element(name = "href", required = false)
    val href: String? = null,
    
    @field:Element(name = "title", required = false)
    @param:Element(name = "title", required = false)
    val title: String? = null,
    
    @field:Element(name = "rel", required = false)
    @param:Element(name = "rel", required = false)
    val rel: String? = null
)
