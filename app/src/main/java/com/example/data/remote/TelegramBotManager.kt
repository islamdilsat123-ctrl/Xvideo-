package com.example.data.remote

import com.example.data.model.CommandType
import com.example.security.SecureVault
import kotlinx.coroutines.CancellationException

data class BotVerificationResult(
    val username: String,
    val firstName: String,
    val botId: Long,
)

data class IncomingBotCommand(
    val updateId: Long,
    val chatId: String,
    val senderName: String,
    val rawText: String,
    val authorized: Boolean,
    val commandType: CommandType?,
    val isHelp: Boolean,
)

class TelegramBotManager(
    private val vault: SecureVault,
    private val api: TelegramBotApi = TelegramBotApi.create(),
) {

    suspend fun verifyToken(token: String): Result<BotVerificationResult> {
        val clean = token.trim()
        if (clean.length < 15 || !clean.contains(":")) {
            return Result.failure(IllegalArgumentException("Enter a valid Telegram Bot API token from @BotFather."))
        }
        return try {
            val response = api.getMe(clean)
            val bot = response.result
            if (response.ok && bot != null) {
                Result.success(
                    BotVerificationResult(
                        username = bot.username.orEmpty(),
                        firstName = bot.firstName.orEmpty(),
                        botId = bot.id
                    )
                )
            } else {
                Result.failure(IllegalStateException(response.description ?: "Telegram rejected the bot token."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Unable to reach Telegram API over HTTPS. Check network connection."))
        }
    }

    suspend fun pollUpdates(authorizedChatId: String): Result<List<IncomingBotCommand>> {
        val token = vault.readTelegramToken()
            ?: return Result.failure(IllegalStateException("No encrypted Telegram bot token configured."))
        val expectedChat = authorizedChatId.trim()
        val lastOffset = vault.readLastTelegramUpdateId().let { if (it > 0L) it + 1L else null }

        return try {
            val response = api.getUpdates(token = token, offset = lastOffset, timeoutSeconds = 2, limit = 20)
            if (!response.ok) {
                return Result.failure(IllegalStateException(response.description ?: "Telegram polling failed."))
            }
            val updates = response.result.orEmpty()
            val commands = mutableListOf<IncomingBotCommand>()
            var highestUpdateId = vault.readLastTelegramUpdateId()

            for (update in updates) {
                if (update.updateId > highestUpdateId) {
                    highestUpdateId = update.updateId
                }
                val msg = update.message ?: continue
                val chatId = msg.chat?.id?.toString() ?: continue
                val text = msg.text?.trim().orEmpty()
                if (text.isEmpty()) continue
                val sender = msg.from?.username?.let { "@$it" }
                    ?: msg.from?.firstName
                    ?: "chat:$chatId"
                val authorized = expectedChat.isNotEmpty() && chatId == expectedChat
                val cmdToken = text.split(Regex("\\s+")).firstOrNull()?.lowercase()?.substringBefore("@").orEmpty()
                val mapped = when (cmdToken) {
                    "/status" -> CommandType.STATUS
                    "/connection" -> CommandType.CONNECTION_STATUS
                    "/share_start" -> CommandType.START_SHARE
                    "/share_stop" -> CommandType.STOP_SHARE
                    "/disconnect" -> CommandType.DISCONNECT
                    else -> null
                }
                commands.add(
                    IncomingBotCommand(
                        updateId = update.updateId,
                        chatId = chatId,
                        senderName = sender,
                        rawText = text.take(80),
                        authorized = authorized,
                        commandType = mapped,
                        isHelp = cmdToken == "/help" || cmdToken == "/start"
                    )
                )
            }

            if (highestUpdateId > vault.readLastTelegramUpdateId()) {
                vault.saveLastTelegramUpdateId(highestUpdateId)
            }
            Result.success(commands)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Telegram sync error: check HTTPS connectivity."))
        }
    }

    suspend fun sendReply(chatId: String, text: String): Result<Unit> {
        val token = vault.readTelegramToken()
            ?: return Result.failure(IllegalStateException("Telegram bot token not configured."))
        val target = chatId.trim()
        if (target.isEmpty()) {
            return Result.failure(IllegalArgumentException("Authorized Chat ID is required."))
        }
        return try {
            val response = api.sendMessage(token = token, chatId = target, text = text.take(4000))
            if (response.ok) Result.success(Unit)
            else Result.failure(IllegalStateException(response.description ?: "Telegram sendMessage failed."))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Failed to deliver Telegram message."))
        }
    }
}
