package com.jianji.ledger.update

import kotlinx.coroutines.CancellationException

class GitHubReleaseClient(
    private val fetcher: ReleaseFetcher,
    private val parser: ReleaseParser = ReleaseParser(),
    private val deviceAbis: List<String> = emptyList(),
) : UpdateChecker {
    override suspend fun check(currentVersionName: String): UpdateCheckResult {
        val raw = try {
            fetcher.fetchLatestReleaseJson()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return UpdateCheckResult.Failed("无法连接更新服务，请检查网络")
        }
        val info = parser.parse(raw, deviceAbis) ?: return UpdateCheckResult.Failed("更新信息格式异常")
        return if (VersionComparator.isNewer(info.versionName, currentVersionName)) {
            UpdateCheckResult.Available(info)
        } else {
            UpdateCheckResult.UpToDate
        }
    }
}
