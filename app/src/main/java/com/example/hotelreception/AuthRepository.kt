package com.example.hotelreception

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

// =====================================================================
// РЕПОЗИТОРИЙ ВХОДА. Единственное место, которое знает про Firebase.
//  - Firebase Auth: регистрация, вход, выход. Сессия хранится самим Firebase между запусками.
//  - Firestore: профиль users/{uid} (имя, email, роль). Роль выдаёт только IT-менеджер, при регистрации всегда PENDING (без доступа).
//  - Room: кэш профиля. Приложение открывается и без интернета, а роль берётся из кэша.
// ViewModel получает готовый поток SessionState и не видит ни Firebase, ни Room.
// =====================================================================

sealed interface SessionState {
    data object Loading : SessionState                                   // проверяем, вошёл ли пользователь
    data object Guest : SessionState                                     // не вошёл
    data class SignedIn(val profile: UserProfile) : SessionState         // вошёл, профиль известен
    data class ProfileUnavailable(val message: String) : SessionState    // вошёл, но профиль не загрузить и в кэше его нет
}

class AuthRepository(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val dao: UserProfileDao,
    private val scope: CoroutineScope,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val syncError = MutableStateFlow<String?>(null)

    // true, пока идёт регистрация: профиль создаёт сама регистрация, а не «самолечение» ниже
    @Volatile
    private var registering = false

    // Кто сейчас вошёл. Firebase присылает значение сразу при подписке и потом при каждом входе и выходе.
    private val authUser: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged { old, new -> old?.uid == new?.uid }

    // Состояние сессии для приложения: гость, вошёл или профиль недоступен
    @OptIn(ExperimentalCoroutinesApi::class)
    val session: Flow<SessionState> = authUser.flatMapLatest { user ->
        if (user == null) {
            flowOf(SessionState.Guest)
        } else {
            combine(dao.observe(user.uid), syncError) { cached, error ->
                when {
                    cached != null -> SessionState.SignedIn(cached.toDomain())
                    error != null -> SessionState.ProfileUnavailable(error)
                    else -> SessionState.Loading
                }
            }
        }
    }

    init {
        // Пока человек вошёл, слушаем его документ в Firestore и складываем в Room.
        // Если IT-менеджер сменит роль, она обновится на телефоне без перезапуска.
        scope.launch {
            authUser.collectLatest { user -> if (user != null) syncProfile(user) }
        }
    }

    // ---------- Управление пользователями (только IT-менеджер) ----------

    // Все пользователи. Правила Firestore отдадут список только IT-менеджеру, остальным придёт отказ.
    fun observeUsers(): Flow<List<UserProfile>> = callbackFlow {
        val registration = db.collection("users").addSnapshotListener { snap, error ->
            if (error != null) {
                close(error)
            } else if (snap != null) {
                trySend(snap.documents.map { doc ->
                    val dto = doc.toUserDto(null)
                    UserProfile(uid = doc.id, email = dto.email, name = dto.name, role = Role.fromCode(dto.role))
                })
            }
        }
        awaitClose { registration.remove() }
    }

    // Назначить роль. Проверяем право здесь, а настоящую защиту дают правила Firestore на сервере.
    suspend fun setRole(uid: String, role: Role): Result<Unit> = safe {
        if (!Access.can(Permission.MANAGE_USERS)) throw SecurityException(Access.DENIED)
        // Свою роль менять нельзя: иначе единственный IT-менеджер мог бы случайно лишить доступа сам себя
        if (uid == auth.currentUser?.uid) throw SecurityException("Свою роль менять нельзя")
        val done = withTimeoutOrNull(WRITE_TIMEOUT_MILLIS) {
            db.collection("users").document(uid).update("role", role.name).await()
            true
        }
        if (done == null) throw IOException("Нет связи с сервером")
    }

    // Повторить загрузку профиля (кнопка на экране ошибки)
    fun retrySync() {
        val user = auth.currentUser ?: return
        scope.launch { syncProfile(user) }
    }

    private suspend fun syncProfile(user: FirebaseUser) {
        syncError.value = null
        try {
            profileSnapshots(user.uid).collect { snap ->
                when {
                    // Пока запись ещё не подтверждена сервером (hasPendingWrites), в кэш её не кладём:
                    // иначе при отказе сервера человек на секунду увидит «успех», а потом вылетит
                    snap.exists() && snap.metadata.hasPendingWrites() -> Unit
                    snap.exists() -> {
                        dao.upsert(snap.toUserDto(user.email).toEntity(user.uid, clock()))
                        syncError.value = null
                    }
                    // Документа нет на сервере (не из кэша) и это не момент регистрации: создаём профиль PENDING
                    !snap.metadata.isFromCache && !registering -> createMissingProfile(user)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            syncError.value = "Не удалось загрузить профиль. Проверьте интернет и повторите"
        }
    }

    private fun profileSnapshots(uid: String): Flow<DocumentSnapshot> = callbackFlow {
        val registration = db.collection("users").document(uid).addSnapshotListener { snap, error ->
            if (error != null) close(error) else if (snap != null) trySend(snap)
        }
        awaitClose { registration.remove() }
    }

    private suspend fun createMissingProfile(user: FirebaseUser) {
        val email = user.email.orEmpty()
        val name = email.substringBefore('@').ifBlank { "Сотрудник" }
        db.collection("users").document(user.uid).set(newProfileFields(name, email)).await()
    }

    // Поля нового профиля. Роль всегда PENDING (ждёт одобрения): правила Firestore не дадут создать другую.
    private fun newProfileFields(name: String, email: String): Map<String, Any> = mapOf(
        "name" to name,
        "email" to email,
        "role" to Role.PENDING.name,
        "createdAt" to FieldValue.serverTimestamp()
    )

    suspend fun signIn(email: String, password: String): Result<Unit> = safe {
        auth.signInWithEmailAndPassword(email.trim(), password).await()
    }

    suspend fun signUp(name: String, email: String, password: String): Result<Unit> = safe {
        registering = true
        try {
            val user = auth.createUserWithEmailAndPassword(email.trim(), password).await().user
                ?: throw IllegalStateException("Пользователь не создан")
            try {
                // Запись в Firestore без сети зависает до появления связи, поэтому ждём не дольше 15 секунд
                val saved = withTimeoutOrNull(WRITE_TIMEOUT_MILLIS) {
                    db.collection("users").document(user.uid).set(newProfileFields(name.trim(), email.trim())).await()
                    true
                }
                if (saved == null) throw IOException("Нет связи с сервером")
            } catch (e: Exception) {
                // Профиль не записался: удаляем только что созданный аккаунт, чтобы не осталось «пустого» входа
                runCatching { user.delete().await() }
                throw e
            }
        } finally {
            registering = false
        }
    }

    suspend fun signOut() {
        auth.signOut()
        dao.deleteAll()          // кэш профиля прошлого пользователя на телефоне не оставляем
        syncError.value = null
    }

    // Выполняет блок и превращает исключение в Result. Отмену корутины не глотаем.
    private suspend fun <T> safe(block: suspend () -> T): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        private const val WRITE_TIMEOUT_MILLIS = 15_000L

        @Volatile
        private var _instance: AuthRepository? = null

        val instance: AuthRepository
            get() = checkNotNull(_instance) { "AuthRepository не создан: проверьте HotelApp" }

        // false, если Firebase не настроен (нет личного google-services.json, см. README)
        val isAvailable: Boolean get() = _instance != null

        fun init(dao: UserProfileDao) {
            if (_instance == null) {
                _instance = AuthRepository(
                    auth = FirebaseAuth.getInstance(),
                    db = FirebaseFirestore.getInstance(),
                    dao = dao,
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
                )
            }
        }
    }
}

// Документ Firestore -> DTO. Недостающие поля заменяем безопасными значениями.
fun DocumentSnapshot.toUserDto(fallbackEmail: String?): UserDto = UserDto(
    name = getString("name").orEmpty().ifBlank { "Сотрудник" },
    email = getString("email") ?: fallbackEmail.orEmpty(),
    role = getString("role").orEmpty()
)

// Понятный русский текст вместо технической ошибки Firebase.
// При входе «нет такого email» и «неверный пароль» не различаем: так нельзя выяснить, кто зарегистрирован.
fun Throwable.toAuthMessage(): String = when (this) {
    is FirebaseAuthUserCollisionException -> "Этот email уже зарегистрирован"
    is FirebaseAuthWeakPasswordException -> "Слишком простой пароль"
    is FirebaseAuthInvalidUserException,
    is FirebaseAuthInvalidCredentialsException -> "Неверный email или пароль"
    is FirebaseTooManyRequestsException -> "Слишком много попыток. Подождите и повторите"
    // Firestore: сервер не разрешил запись (правила доступа) или недоступен
    is FirebaseFirestoreException -> when (code) {
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "Сервер не разрешил это действие. Сообщите IT-менеджеру"
        FirebaseFirestoreException.Code.UNAVAILABLE -> "Нет связи с сервером. Проверьте интернет"
        else -> "Не удалось сохранить профиль. Попробуйте ещё раз"
    }
    is FirebaseNetworkException,
    is IOException -> "Нет связи с сервером. Проверьте интернет"
    is SecurityException -> message ?: Access.DENIED
    else -> "Не удалось выполнить действие. Попробуйте ещё раз"
}
