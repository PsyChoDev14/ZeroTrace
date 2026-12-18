package lk.novalink.zerotrace.data.repository

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import lk.novalink.zerotrace.core.SubscriptionImport
import lk.novalink.zerotrace.data.model.ProxyConfig
import lk.novalink.zerotrace.parser.ConfigParser
import lk.novalink.zerotrace.data.model.ProxyProtocol
import java.util.UUID

class ConfigRepository(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _configs = MutableStateFlow<List<ProxyConfig>>(emptyList())
    val configs: StateFlow<List<ProxyConfig>> = _configs.asStateFlow()

    private val _selectedConfigId = MutableStateFlow<String?>(null)
    val selectedConfigId: StateFlow<String?> = _selectedConfigId.asStateFlow()

    init {
        loadConfigs()
    }

    private fun loadConfigs() {
        val json = prefs.getString(KEY_CONFIGS, null)
        val list: MutableList<ProxyConfig> = if (!json.isNullOrEmpty()) {
            val type = object : TypeToken<List<ProxyConfig>>() {}.type
            val loaded: MutableList<ProxyConfig> = gson.fromJson(json, type) ?: mutableListOf()
            // Clean up any old dummy sample if present
            loaded.removeAll { it.uuid == "11111111-2222-3333-4444-555555555555" || it.server == "sg.novalink.lk" }
            // Repair configs saved by versions <= 1.4.1, which turned "host:port/?..." into port 443.
            loaded.replaceAll { repairWrongPort(it) }
            loaded
        } else {
            mutableListOf()
        }

        _configs.value = list
        val savedSelectedId = prefs.getString(KEY_SELECTED_ID, null)
        _selectedConfigId.value = if (list.any { it.id == savedSelectedId }) savedSelectedId else list.firstOrNull()?.id

        saveConfigsInternal(list)
        if (_selectedConfigId.value != null) {
            prefs.edit().putString(KEY_SELECTED_ID, _selectedConfigId.value).apply()
        } else {
            prefs.edit().remove(KEY_SELECTED_ID).apply()
        }
    }

    fun addConfig(config: ProxyConfig, setAsSelected: Boolean = true) {
        val current = _configs.value.toMutableList()
        // If config with same id exists, replace, else prepend
        val index = current.indexOfFirst { it.id == config.id }
        if (index >= 0) {
            current[index] = config
        } else {
            current.add(0, config)
        }
        saveConfigsInternal(current)

        if (setAsSelected || _selectedConfigId.value == null) {
            setSelectedConfig(config.id)
        }
    }

    fun addConfigs(newConfigs: List<ProxyConfig>) {
        if (newConfigs.isEmpty()) return
        val current = _configs.value.toMutableList()
        for (cfg in newConfigs.reversed()) {
            val idx = current.indexOfFirst { it.id == cfg.id }
            if (idx >= 0) {
                current[idx] = cfg
            } else {
                current.add(0, cfg)
            }
        }
        saveConfigsInternal(current)
        if (_selectedConfigId.value == null && current.isNotEmpty()) {
            setSelectedConfig(current.first().id)
        }
    }

    /** Adds imported servers, skipping any whose link is already saved. Returns how many were added. */
    fun importConfigs(imported: List<ProxyConfig>): Int {
        val known = _configs.value.map { it.rawConfig }.toMutableSet()
        val fresh = imported.filter { it.rawConfig.isNotBlank() && known.add(it.rawConfig) }
        addConfigs(fresh)
        return fresh.size
    }

    /** Imports whatever was pasted: one link, several links, a JSON config or a subscription link. */
    suspend fun importText(text: String): Result<String> = runCatching {
        val found = when {
            SubscriptionImport.isSubscriptionUrl(text) -> SubscriptionImport.fetch(text).getOrThrow()
            text.trim().startsWith("{") -> listOfNotNull(ConfigParser.parseSingle(text))
            else -> ConfigParser.parseMultiple(text)
        }
        if (found.isEmpty()) error("That is not a server link ZeroTrace understands")
        when (val added = importConfigs(found)) {
            0 -> error("Already added")
            1 -> "Added ${found.last().name}"
            else -> "Added $added servers"
        }
    }

    fun deleteConfig(configId: String) {
        val current = _configs.value.toMutableList()
        current.removeAll { it.id == configId }
        saveConfigsInternal(current)

        if (_selectedConfigId.value == configId) {
            val newSelected = current.firstOrNull()?.id
            setSelectedConfig(newSelected)
        }
    }

    fun updatePing(configId: String, pingMs: Long) {
        val current = _configs.value.toMutableList()
        val index = current.indexOfFirst { it.id == configId }
        if (index >= 0) {
            current[index] = current[index].copy(pingMs = pingMs)
            saveConfigsInternal(current)
        }
    }

    fun setSelectedConfig(configId: String?) {
        _selectedConfigId.value = configId
        prefs.edit().putString(KEY_SELECTED_ID, configId).apply()
    }

    fun getSelectedConfig(): ProxyConfig? {
        val selectedId = _selectedConfigId.value ?: return null
        return _configs.value.find { it.id == selectedId }
    }

    /**
     * Makes the synced (subscriptionId != null) configs exactly match this account's active
     * subscriptions: another account's configs, expired plans and cancelled plans are dropped.
     * Manual configs are never touched. [activeIds] must cover every active subscription, including
     * ones whose link failed to parse, so a parse failure can't delete an existing config.
     */
    fun syncSubscriptions(activeIds: Set<Long>, parsed: List<ProxyConfig>) {
        val next = planSync(_configs.value, activeIds, parsed)
        saveConfigsInternal(next)
        if (next.none { it.id == _selectedConfigId.value }) {
            setSelectedConfig(next.firstOrNull()?.id)
        }
    }

    fun clearAllConfigs() {
        saveConfigsInternal(emptyList())
        setSelectedConfig(null)
    }

    private fun saveConfigsInternal(list: List<ProxyConfig>) {
        _configs.value = list
        val json = gson.toJson(list)
        prefs.edit().putString(KEY_CONFIGS, json).apply()
    }

    companion object {
        /**
         * Versions <= 1.4.1 saved "vless://id@host:45535/?..." with port 443 (the "/" broke the port
         * parse). If the stored port is 443 but the original link says otherwise, use the link's port.
         * Only touches 443, so a port the user edited by hand is left alone.
         */
        fun repairWrongPort(cfg: ProxyConfig): ProxyConfig {
            if (cfg.port != 443 || cfg.protocol !in setOf(ProxyProtocol.VLESS, ProxyProtocol.TROJAN)) return cfg
            val fromLink = ConfigParser.parseSingle(cfg.rawConfig) ?: return cfg
            return if (fromLink.server == cfg.server && fromLink.port != 443) cfg.copy(port = fromLink.port) else cfg
        }

        /** Pure so the account-switch / expiry rules can be unit-tested. */
        fun planSync(current: List<ProxyConfig>, activeIds: Set<Long>, parsed: List<ProxyConfig>): List<ProxyConfig> {
            val next = current
                .filter { cfg -> cfg.subscriptionId?.let { it in activeIds } ?: true }
                .toMutableList()
            for (fresh in parsed.reversed()) {
                val subId = fresh.subscriptionId ?: continue
                val idx = next.indexOfFirst { it.subscriptionId == subId }
                if (idx >= 0) {
                    // Update in place, keeping identity and what the user already measured.
                    val old = next[idx]
                    next[idx] = fresh.copy(id = old.id, pingMs = old.pingMs, createdAt = old.createdAt)
                } else {
                    next.add(0, fresh)
                }
            }
            return next
        }

        private const val PREFS_NAME = "zerotrace_configs_pref"
        private const val KEY_CONFIGS = "saved_configs_json"
        private const val KEY_SELECTED_ID = "selected_config_id"
    }
}
