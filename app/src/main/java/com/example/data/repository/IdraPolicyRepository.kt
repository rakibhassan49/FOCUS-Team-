package com.example.data.repository

import android.content.Context
import android.view.ViewGroup
import com.example.data.local.OfflineCacheDao
import com.example.data.local.OfflineCacheEntity
import com.example.data.local.OfflineJsonCache
import com.example.data.remote.IdraPortalGateway
import com.example.domain.policy.IdraInsuranceCatalog
import com.example.domain.policy.IdraPortalParseOutcome
import com.example.domain.policy.LifeInsuranceCompany
import com.example.domain.policy.PolicySearchQuery
import com.example.domain.policy.PolicySearchResult
import com.example.domain.time.BangladeshTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

class IdraPolicyRepository(
    private val userId: String,
    private val gateway: IdraPortalGateway,
    private val offlineCacheDao: OfflineCacheDao?
) {
    private val historyCacheKey = "${userId}_idra_policy_history"

    val companies: StateFlow<List<LifeInsuranceCompany>> = gateway.discoveredCompanies

    fun observeHistory(): Flow<List<PolicySearchResult>> {
        val dao = offlineCacheDao ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return dao.observeByKey(historyCacheKey)
            .map { entity ->
                if (entity == null) emptyList()
                else OfflineJsonCache.decodePolicySearchHistory(entity.jsonPayload)
            }
            .catch { emit(emptyList()) }
    }

    fun bindHostContext(context: Context) {
        gateway.bindHostContext(context)
    }

    fun attachWebView(container: ViewGroup) {
        gateway.attachWebView(container)
    }

    fun detachWebView() {
        gateway.detachWebView()
    }

    suspend fun searchPolicy(
        query: PolicySearchQuery,
        onStatusUpdate: (String) -> Unit
    ): IdraPortalParseOutcome {
        val normalizedPolicyNo = IdraInsuranceCatalog.normalizePolicyNumber(query.policyNumber)
        if (normalizedPolicyNo.isBlank()) {
            return IdraPortalParseOutcome.Error("অনুগ্রহ করে সঠিক পলিসি নাম্বার লিখুন।")
        }
        if (!IdraInsuranceCatalog.isValidNonFutureDob(query.dobIso)) {
            return IdraPortalParseOutcome.Error("সঠিক জন্ম তারিখ নির্বাচন করুন (ভবিষ্যতের তারিখ গ্রহণযোগ্য নয়)।")
        }

        val normalizedQuery = query.copy(policyNumber = normalizedPolicyNo)
        val outcome = gateway.searchPolicy(normalizedQuery, onStatusUpdate)
        if (outcome is IdraPortalParseOutcome.Found) {
            saveResultToHistory(outcome.result)
        }
        return outcome
    }

    suspend fun collectAfterVerification(
        query: PolicySearchQuery
    ): IdraPortalParseOutcome {
        val normalizedQuery = query.copy(
            policyNumber = IdraInsuranceCatalog.normalizePolicyNumber(query.policyNumber)
        )
        val outcome = gateway.collectResultAfterVerification(normalizedQuery)
        if (outcome is IdraPortalParseOutcome.Found) {
            saveResultToHistory(outcome.result)
        }
        return outcome
    }

    suspend fun fetchReceiptDetail(
        result: PolicySearchResult,
        tableIndex: Int,
        rowIndex: Int
    ): Result<com.example.domain.policy.PolicyReceiptDetail> {
        val company = IdraInsuranceCatalog.DEFAULT_COMPANIES.firstOrNull {
            it.nameEn.equals(result.companyNameEn, ignoreCase = true) ||
                it.nameBn.equals(result.companyNameBn, ignoreCase = true)
        } ?: IdraInsuranceCatalog.GUARDIAN_LIFE.copy(
            nameEn = result.companyNameEn.ifBlank { IdraInsuranceCatalog.GUARDIAN_LIFE.nameEn },
            nameBn = result.companyNameBn.ifBlank { IdraInsuranceCatalog.GUARDIAN_LIFE.nameBn }
        )
        val table = result.paymentTables.getOrNull(tableIndex)
            ?: return Result.failure(IllegalStateException("পেমেন্ট টেবিল পাওয়া যায়নি"))
        val rowCells = table.rows.getOrNull(rowIndex) ?: emptyList()
        val existingDetail = table.receiptDetails.firstOrNull { it.rowIndex == rowIndex }
        if (existingDetail != null && existingDetail.hasDetails) {
            return Result.success(existingDetail)
        }
        val query = PolicySearchQuery(
            company = company,
            policyNumber = IdraInsuranceCatalog.normalizePolicyNumber(result.policyNumber),
            dobIso = result.dobIso
        )
        return gateway.fetchReceiptDetail(
            query = query,
            tableIndex = tableIndex,
            rowIndex = rowIndex,
            headers = table.headers,
            rowCells = rowCells,
            actionHref = existingDetail?.actionHref.orEmpty()
        )
    }

    suspend fun persistUpdatedResult(result: PolicySearchResult) {
        saveResultToHistory(result)
    }

    private suspend fun saveResultToHistory(result: PolicySearchResult) {
        val dao = offlineCacheDao ?: return
        runCatching {
            val existing = dao.getByKeyOnce(historyCacheKey)
                ?.let { OfflineJsonCache.decodePolicySearchHistory(it.jsonPayload) }
                .orEmpty()
            val deduplicated = listOf(result) + existing.filterNot { prev ->
                prev.policyNumber.equals(result.policyNumber, ignoreCase = true) &&
                    prev.companyNameEn.equals(result.companyNameEn, ignoreCase = true) &&
                    prev.dobIso == result.dobIso
            }
            dao.upsert(
                OfflineCacheEntity(
                    cacheKey = historyCacheKey,
                    jsonPayload = OfflineJsonCache.encodePolicySearchHistory(
                        deduplicated.take(MAX_RECENT_POLICY_SEARCHES)
                    ),
                    updatedAtEpochMs = BangladeshTime.nowEpochMs()
                )
            )
        }
    }

    companion object {
        const val MAX_RECENT_POLICY_SEARCHES = 10
    }

    suspend fun getHistoryOnce(): List<PolicySearchResult> {
        val dao = offlineCacheDao ?: return emptyList()
        return runCatching {
            val entity = dao.getByKeyOnce(historyCacheKey) ?: return emptyList()
            OfflineJsonCache.decodePolicySearchHistory(entity.jsonPayload)
        }.getOrDefault(emptyList())
    }

    suspend fun restoreHistory(items: List<PolicySearchResult>) {
        val dao = offlineCacheDao ?: return
        runCatching {
            val existing = getHistoryOnce()
            val merged = (items + existing).distinctBy { r ->
                "${r.companyNameEn.lowercase()}|${r.policyNumber.lowercase()}|${r.dobIso}"
            }.take(MAX_RECENT_POLICY_SEARCHES)
            dao.upsert(
                OfflineCacheEntity(
                    cacheKey = historyCacheKey,
                    jsonPayload = OfflineJsonCache.encodePolicySearchHistory(merged),
                    updatedAtEpochMs = BangladeshTime.nowEpochMs()
                )
            )
        }
    }

    suspend fun clearHistory() {
        val dao = offlineCacheDao ?: return
        runCatching {
            dao.upsert(
                OfflineCacheEntity(
                    cacheKey = historyCacheKey,
                    jsonPayload = "[]",
                    updatedAtEpochMs = BangladeshTime.nowEpochMs()
                )
            )
        }
    }

    fun release() {
        gateway.release()
    }
}
