package com.oklookat.spectra.model

import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName

object DPNrayConfigBuild {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    fun buildFullConfig(proxyOutbound: Outbound<*>, mtu: Int = 9000): String {
        val config = DPNrayFullConfig(
            log = Log(loglevel = "warning"),
            dns = Dns(
                queryStrategy = "UseIPv4",
                servers = listOf(
                    DnsServer(address = "1.1.1.1"),
                    DnsServer(address = "8.8.8.8"),
                    DnsServer(address = "https://1.1.1.1/dns-query")
                )
            ),
            routing = Routing(
                domainStrategy = "AsIs",
                rules = listOf(
                    RoutingRule(
                        type = "field",
                        port = "53",
                        outboundTag = "dns-out"
                    ),
                    RoutingRule(
                        type = "field",
                        ip = listOf("geoip:private"),
                        outboundTag = "direct-out"
                    ),
                    RoutingRule(
                        type = "field",
                        protocol = listOf("bittorrent"),
                        outboundTag = "direct-out"
                    )
                )
            ),
            inbounds = listOf(
                Inbound(
                    protocol = "tun",
                    tag = "tun-in",
                    settings = TunSettings(
                        name = "DPNray0",
                        mtu = mtu.coerceIn(1280, 1500),
                        userLevel = 0
                    ),
                    sniffing = Sniffing(
                        enabled = true,
                        destOverride = listOf("http", "tls")
                    )
                )
            ),
            outbounds = listOf(
                proxyOutbound.copy(tag = "proxy-out"),
                Outbound(
                    tag = "direct-out",
                    protocol = "freedom",
                    settings = FreedomSettings(targetStrategy = "UseIPv4")
                ),
                Outbound(
                    protocol = "dns",
                    tag = "dns-out",
                    settings = DnsOutboundSettings(nonIPQuery = "skip")
                ),
                Outbound(
                    tag = "block-out",
                    protocol = "blackhole",
                    settings = BlackholeSettings(response = BlackholeResponse(type = "http"))
                )
            )
        )
        return gson.toJson(config)
    }

    fun buildDelayTestConfig(proxyOutbound: Outbound<*>): String {
        val config = DPNrayFullConfig(
            log = Log(loglevel = "warning"),
            dns = Dns(
                queryStrategy = "UseIPv4",
                servers = listOf(
                    DnsServer(address = "1.1.1.1"),
                    DnsServer(address = "8.8.8.8")
                )
            ),
            routing = Routing(
                domainStrategy = "AsIs",
                rules = listOf(
                    RoutingRule(
                        type = "field",
                        protocol = listOf("bittorrent"),
                        outboundTag = "direct-out"
                    )
                )
            ),
            inbounds = listOf(
                Inbound(
                    protocol = "socks",
                    tag = "socks-in",
                    listen = "127.0.0.1",
                    port = 0,
                    settings = mapOf(
                        "auth" to "noauth",
                        "udp" to true,
                        "userLevel" to 8
                    ),
                    sniffing = Sniffing(
                        enabled = true,
                        destOverride = listOf("http", "tls")
                    )
                )
            ),
            outbounds = listOf(
                proxyOutbound.copy(tag = "proxy-out"),
                Outbound(
                    tag = "direct-out",
                    protocol = "freedom",
                    settings = FreedomSettings(targetStrategy = "UseIPv4")
                ),
                Outbound(
                    tag = "block-out",
                    protocol = "blackhole",
                    settings = BlackholeSettings(response = BlackholeResponse(type = "http"))
                )
            )
        )
        return gson.toJson(config)
    }

    fun buildSocksRelayConfig(
        socksHost: String,
        socksPort: Int,
        mtu: Int = 9000
    ): String {
        val socksOutbound = Outbound(
            protocol = "socks",
            settings = SocksSettings(
                servers = listOf(
                    SocksServer(address = socksHost, port = socksPort)
                )
            )
        )
        return buildFullConfig(proxyOutbound = socksOutbound, mtu = mtu)
    }

    fun fromShareLink(link: ShareLink): Outbound<*>? {
        return when (link) {
            is ShareLink.Vless -> vlessOutbound(link)
            is ShareLink.Vmess -> vmessOutbound(link)
            is ShareLink.VmessLegacy -> vmessLegacyOutbound(link)
            is ShareLink.Trojan -> trojanOutbound(link)
            is ShareLink.Shadowsocks -> shadowsocksOutbound(link)
        }
    }

    private fun vlessOutbound(link: ShareLink.Vless): Outbound<VlessSettings> {
        return Outbound(
            protocol = "vless",
            settings = VlessSettings(
                vnext = listOf(
                    VNext(
                        address = link.host,
                        port = link.port,
                        users = listOf(
                            VlessUser(
                                id = link.uuid.toString(),
                                encryption = link.encryption,
                                flow = link.flow.takeIf { it.isNotBlank() }
                            )
                        )
                    )
                )
            ),
            streamSettings = buildStreamSettings(link.security, link.transport, link.sni, link.params)
        )
    }

    private fun vmessOutbound(link: ShareLink.Vmess): Outbound<VmessSettings> {
        return Outbound(
            protocol = "vmess",
            settings = VmessSettings(
                vnext = listOf(
                    VNext(
                        address = link.host,
                        port = link.port,
                        users = listOf(
                            VmessUser(
                                id = link.uuid.toString(),
                                security = link.encryption,
                                alterId = 0
                            )
                        )
                    )
                )
            ),
            streamSettings = buildStreamSettings(link.security, link.transport, link.sni, link.params)
        )
    }

    private fun vmessLegacyOutbound(link: ShareLink.VmessLegacy): Outbound<VmessSettings> {
        val params = mutableMapOf<String, String>()
        link.path?.let { params["path"] = it }
        link.type?.let { params["type"] = it }
        return Outbound(
            protocol = "vmess",
            settings = VmessSettings(
                vnext = listOf(
                    VNext(
                        address = link.host,
                        port = link.port,
                        users = listOf(
                            VmessUser(
                                id = link.id.toString(),
                                security = link.encryption,
                                alterId = link.aid
                            )
                        )
                    )
                )
            ),
            streamSettings = buildStreamSettings(link.security, link.transport, link.sni ?: link.hostName ?: "", params)
        )
    }

    private fun trojanOutbound(link: ShareLink.Trojan): Outbound<TrojanSettings> {
        return Outbound(
            protocol = "trojan",
            settings = TrojanSettings(
                servers = listOf(
                    TrojanServer(
                        address = link.host,
                        port = link.port,
                        password = link.password
                    )
                )
            ),
            streamSettings = buildStreamSettings(link.params["security"] ?: "tls", link.params["type"] ?: "tcp", link.sni, link.params)
        )
    }

    private fun shadowsocksOutbound(link: ShareLink.Shadowsocks): Outbound<ShadowsocksSettings> {
        return Outbound(
            protocol = "shadowsocks",
            settings = ShadowsocksSettings(
                servers = listOf(
                    ShadowsocksServer(
                        address = link.host,
                        port = link.port,
                        method = link.method,
                        password = link.password
                    )
                )
            )
        )
    }

    private fun buildStreamSettings(security: String, transport: String, sni: String, params: Map<String, String>): StreamSettings {
        val network = when (transport.lowercase()) {
            "raw", "tcp" -> "tcp"
            "h2" -> "http"
            else -> transport.lowercase()
        }

        val realitySettings = if (security == "reality") {
            RealitySettings(
                fingerprint = params["fp"] ?: "edge",
                serverName = sni,
                publicKey = params["pbk"] ?: "",
                shortId = params["sid"] ?: ""
            )
        } else null

        val tlsSettings = if (security == "tls" || security == "xtls") {
            val alpn = params["alpn"]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?: emptyList()
            val allowInsecure = when ((params["allowInsecure"] ?: params["insecure"] ?: "").trim()) {
                "1", "true", "TRUE", "True" -> true
                else -> false
            }
            TlsSettings(
                serverName = sni,
                fingerprint = params["fp"],
                allowInsecure = allowInsecure,
                alpn = alpn
            )
        } else null

        val wsSettings = if (network == "ws") {
            val h = params["host"] ?: sni
            WsSettings(
                path = params["path"] ?: "/",
                host = h,
                headers = mapOf("Host" to h)
            )
        } else null

        val grpcSettings = if (network == "grpc") {
            GrpcSettings(
                serviceName = params["serviceName"] ?: params["service"] ?: "",
                authority = params["authority"] ?: params["host"],
                multiMode = (params["mode"] ?: "").equals("multi", ignoreCase = true)
            )
        } else null

        val httpSettings = if (network == "http") {
            HttpSettings(
                host = listOfNotNull(params["host"]?.takeIf { it.isNotBlank() }),
                path = params["path"] ?: "/"
            )
        } else null

        val httpupgradeSettings = if (network == "httpupgrade") {
            HttpUpgradeSettings(
                host = params["host"] ?: sni,
                path = params["path"] ?: "/"
            )
        } else null

        return StreamSettings(
            network = network,
            security = when (security.lowercase()) {
                "", "none" -> ""
                else -> security.lowercase()
            },
            realitySettings = realitySettings,
            tlsSettings = tlsSettings,
            wsSettings = wsSettings,
            grpcSettings = grpcSettings,
            httpSettings = httpSettings,
            httpupgradeSettings = httpupgradeSettings,
            sockopt = Sockopt(tcpNoDelay = true)
        )
    }
}

// region Data Classes

data class DPNrayFullConfig(
    val log: Log? = Log(),
    val dns: Dns? = null,
    val routing: Routing? = null,
    val inbounds: List<Inbound>,
    val outbounds: List<Outbound<*>>
)

data class Log(
    val loglevel: String = "warning"
)

data class Dns(
    val queryStrategy: String = "UseIPv4",
    val servers: List<DnsServer>
)

data class DnsServer(
    val address: String
)

data class Routing(
    val domainStrategy: String = "AsIs",
    val rules: List<RoutingRule>
)

data class RoutingRule(
    val type: String? = "field",
    @SerializedName("inboundTag")
    val inboundTag: List<String>? = null,
    val port: String? = null,
    val domain: List<String>? = null,
    val ip: List<String>? = null,
    val protocol: List<String>? = null,
    val outboundTag: String
)

data class Inbound(
    val protocol: String,
    val tag: String? = null,
    val listen: String? = null,
    val port: Int? = null,
    val settings: Any,
    val sniffing: Sniffing? = null
)

data class TunSettings(
    @SerializedName("name")
    val name: String = "DPNray0",
    @SerializedName("MTU")
    val mtu: Int = 1500,
    @SerializedName("userLevel")
    val userLevel: Int = 0,
    @SerializedName("stack")
    val stack: String? = null
)

data class Sniffing(
    val enabled: Boolean = true,
    @SerializedName("destOverride")
    val destOverride: List<String> = listOf("http", "tls")
)

data class Outbound<T>(
    val protocol: String,
    val settings: T,
    val tag: String? = null,
    val streamSettings: StreamSettings? = null
)

data class FreedomSettings(
    val targetStrategy: String = "UseIPv4"
)

data class DnsOutboundSettings(
    val nonIPQuery: String = "skip"
)

data class BlackholeSettings(
    val response: BlackholeResponse
)

data class BlackholeResponse(
    val type: String = "http"
)

data class VlessSettings(
    val vnext: List<VNext<VlessUser>>
)

data class VlessUser(
    val id: String,
    val encryption: String = "none",
    val flow: String? = null
)

data class VmessSettings(
    val vnext: List<VNext<VmessUser>>
)

data class VmessUser(
    val id: String,
    val security: String = "auto",
    val alterId: Int = 0
)

data class VNext<TUser>(
    val address: String,
    val port: Int,
    val users: List<TUser>
)

data class TrojanSettings(
    val servers: List<TrojanServer>
)

data class TrojanServer(
    val address: String,
    val port: Int,
    val password: String
)

data class ShadowsocksSettings(
    val servers: List<ShadowsocksServer>
)

data class ShadowsocksServer(
    val address: String,
    val port: Int,
    val method: String,
    val password: String
)

data class SocksSettings(
    val servers: List<SocksServer>
)

data class SocksServer(
    val address: String,
    val port: Int
)

data class StreamSettings(
    val network: String = "tcp",
    val security: String = "",
    val realitySettings: RealitySettings? = null,
    val tlsSettings: TlsSettings? = null,
    val wsSettings: WsSettings? = null,
    val grpcSettings: GrpcSettings? = null,
    val httpSettings: HttpSettings? = null,
    val httpupgradeSettings: HttpUpgradeSettings? = null,
    val sockopt: Sockopt? = null
)

data class RealitySettings(
    val fingerprint: String,
    val serverName: String,
    val publicKey: String,
    val shortId: String
)

data class TlsSettings(
    val serverName: String,
    val fingerprint: String? = null,
    val allowInsecure: Boolean = false,
    val alpn: List<String> = emptyList()
)

data class WsSettings(
    val path: String,
    val host: String? = null,
    val headers: Map<String, String>? = null
)

data class GrpcSettings(
    val serviceName: String,
    val authority: String? = null,
    val multiMode: Boolean = false
)

data class HttpSettings(
    val host: List<String> = emptyList(),
    val path: String = "/"
)

data class HttpUpgradeSettings(
    val host: String,
    val path: String = "/"
)

data class Sockopt(
    val tcpNoDelay: Boolean = true
)
// endregion
