package local.userapps.server

import javax.net.ssl.SSLServerSocketFactory

data class Session(val salt: String, val factory: SSLServerSocketFactory)
