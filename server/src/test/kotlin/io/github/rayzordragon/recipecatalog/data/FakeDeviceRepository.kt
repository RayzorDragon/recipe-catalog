package io.github.rayzordragon.recipecatalog.data

/** Keeps phones in memory, and hands out [notices] once per recipe. */
class FakeDeviceRepository : DeviceRepository {
    /** Every registered phone's token, and whose it is. */
    val owners = LinkedHashMap<String, String>()

    /** What [claimUpdateNotices] returns the first time it's called for a recipe. */
    val notices = HashMap<String, List<UpdateNotice>>()

    override suspend fun register(userId: String, token: String) {
        owners[token] = userId
    }

    override suspend fun unregister(token: String) {
        owners -= token
    }

    override suspend fun claimUpdateNotices(recipeId: String, byEmail: Boolean) = notices.remove(recipeId).orEmpty()
}
