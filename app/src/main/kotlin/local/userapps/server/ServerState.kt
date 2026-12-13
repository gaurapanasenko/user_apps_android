package local.userapps.server

object ServerState {
    @Volatile var running: Boolean = false
    @Volatile var error: String = ""
    @Volatile var userStopped: Boolean = false
}
