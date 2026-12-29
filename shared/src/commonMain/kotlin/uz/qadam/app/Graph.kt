package uz.qadam.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import uz.qadam.app.account.People
import uz.qadam.app.data.Drawer
import uz.qadam.app.data.Ledger
import uz.qadam.app.data.QadamDb
import uz.qadam.app.data.Settings
import uz.qadam.app.data.Vault
import uz.qadam.app.steps.Tracker
import uz.qadam.app.steps.WalkKeeper
import uz.qadam.core.account.Accounts
import uz.qadam.core.account.FirebaseAccounts
import uz.qadam.core.account.Http
import uz.qadam.core.account.PhoneAccounts
import uz.qadam.core.sync.Firestore

/** The parts of the app and how they are connected. Every phone adds its own. */
open class Graph(
    val setup: Setup,
    val device: Device,
    db: QadamDb,
    vault: Vault,
    http: () -> Http,
    drawer: (name: String) -> Drawer,
    install: () -> String,
    accounts: Accounts? = null,
    cloud: Firestore? = null,
) {
    private val net = if (setup.online) http() else null
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = Settings(drawer("settings"))
    val ledger = Ledger(db.steps(), install)
    val walks = WalkKeeper(drawer("walk"))
    val people = People(
        device, scope, settings, vault, db.people(), ledger,
        accounts = accounts
            ?: net?.let { FirebaseAccounts(it, setup.firebaseKey) }
            ?: PhoneAccounts({ vault[PHONE_ACCOUNTS] }, { vault[PHONE_ACCOUNTS] = it }),
        cloud = cloud ?: net?.let { Firestore(it, setup.firebaseProject) },
        endWalk = { owner -> walks.finish()?.let { ledger.saveWalk(owner, it) } },
    )
    val tracker = Tracker(device, settings, people, ledger, walks)

    private companion object {
        const val PHONE_ACCOUNTS = "people"
    }
}
