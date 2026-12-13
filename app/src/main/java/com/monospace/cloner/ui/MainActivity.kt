package com.monospace.cloner.ui

import android.app.Activity
import android.app.ActivityManager
import android.app.Dialog
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.monospace.cloner.R
import com.monospace.cloner.model.ClonedAppTile
import com.monospace.cloner.model.HostAppItem
import top.niunaijun.blackbox.BlackBoxCore
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class MainActivity : Activity() {

    private val bgExecutor: ExecutorService = Executors.newFixedThreadPool(2)
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var iconCache: IconCache

    private lateinit var tvHeaderSubtitle: TextView
    private lateinit var tvRamBadge: TextView
    private lateinit var tabClones: TextView
    private lateinit var tabAddApp: TextView
    private lateinit var panelClones: View
    private lateinit var panelAddApp: View
    private lateinit var gvClones: GridView
    private lateinit var emptyClonesView: View
    private lateinit var etSearch: EditText
    private lateinit var btnToggleSystem: TextView
    private lateinit var progressApps: ProgressBar
    private lateinit var lvHostApps: ListView
    private lateinit var bannerBusy: View
    private lateinit var tvBusyMsg: TextView

    private lateinit var clonesAdapter: ClonesGridAdapter
    private lateinit var hostAdapter: HostListAdapter

    private var allHostApps: List<HostAppItem> = emptyList()
    private var showSystemApps = false
    private var searchQuery = ""
    private var isClonesTab = true
    private var isBusy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        iconCache = IconCache(this, bgExecutor)
        bindViews()
        setupAdapters()
        setupListeners()
        updateRamBadge()
    }

    override fun onResume() {
        super.onResume()
        refreshClones()
    }

    override fun onDestroy() {
        super.onDestroy()
        bgExecutor.shutdownNow()
    }

    private fun bindViews() {
        tvHeaderSubtitle = findViewById(R.id.tvHeaderSubtitle)
        tvRamBadge = findViewById(R.id.tvRamBadge)
        tabClones = findViewById(R.id.tabClones)
        tabAddApp = findViewById(R.id.tabAddApp)
        panelClones = findViewById(R.id.panelClones)
        panelAddApp = findViewById(R.id.panelAddApp)
        gvClones = findViewById(R.id.gvClones)
        emptyClonesView = findViewById(R.id.emptyClonesView)
        etSearch = findViewById(R.id.etSearch)
        btnToggleSystem = findViewById(R.id.btnToggleSystem)
        progressApps = findViewById(R.id.progressApps)
        lvHostApps = findViewById(R.id.lvHostApps)
        bannerBusy = findViewById(R.id.bannerBusy)
        tvBusyMsg = findViewById(R.id.tvBusyMsg)
    }

    private fun setupAdapters() {
        clonesAdapter = ClonesGridAdapter()
        gvClones.adapter = clonesAdapter
        gvClones.setOnItemClickListener { _, _, pos, _ ->
            launchClone(clonesAdapter.getItem(pos))
        }
        gvClones.setOnItemLongClickListener { _, _, pos, _ ->
            showCloneActions(clonesAdapter.getItem(pos))
            true
        }

        hostAdapter = HostListAdapter()
        lvHostApps.adapter = hostAdapter
        lvHostApps.setOnItemClickListener { _, _, pos, _ ->
            cloneApp(hostAdapter.getItem(pos))
        }
    }

    private fun setupListeners() {
        tabClones.setOnClickListener { switchTab(clonesTab = true) }
        tabAddApp.setOnClickListener { switchTab(clonesTab = false) }
        findViewById<View>(R.id.btnEmptyAddApp).setOnClickListener { switchTab(clonesTab = false) }

        btnToggleSystem.setOnClickListener {
            showSystemApps = !showSystemApps
            btnToggleSystem.text = if (showSystemApps) "All" else "User"
            filterHostApps()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s?.toString()?.trim().orEmpty()
                filterHostApps()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    private fun switchTab(clonesTab: Boolean) {
        isClonesTab = clonesTab
        if (clonesTab) {
            panelClones.visibility = View.VISIBLE
            panelAddApp.visibility = View.GONE
            tabClones.setBackgroundResource(R.drawable.bg_pill_selected)
            tabClones.setTextColor(getColor(R.color.text_primary))
            tabAddApp.background = null
            tabAddApp.setTextColor(getColor(R.color.text_secondary))
            refreshClones()
        } else {
            panelClones.visibility = View.GONE
            panelAddApp.visibility = View.VISIBLE
            tabAddApp.setBackgroundResource(R.drawable.bg_pill_selected)
            tabAddApp.setTextColor(getColor(R.color.text_primary))
            tabClones.background = null
            tabClones.setTextColor(getColor(R.color.text_secondary))
            loadHostApps()
        }
    }

    private fun updateRamBadge() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val availGb = mi.availMem / (1024f * 1024f * 1024f)
        tvRamBadge.text = "${"%.1f".format(availGb)} GB free"
    }

    private fun setBusy(busy: Boolean, msg: String = "") {
        isBusy = busy
        if (busy) {
            tvBusyMsg.text = msg
            bannerBusy.visibility = View.VISIBLE
        } else {
            bannerBusy.visibility = View.GONE
        }
    }

    private fun refreshClones() {
        bgExecutor.execute {
            val core = BlackBoxCore.get()
            var users = core.users.orEmpty()
            if (users.none { it.id == 0 }) {
                core.createUser(0)
                users = core.users.orEmpty()
            }

            val pm = packageManager
            val rawList = ArrayList<Triple<String, String, Int>>()
            for (user in users.sortedBy { it.id }) {
                val installed = core.getInstalledApplications(0, user.id).orEmpty()
                for (appInfo in installed) {
                    val label = runCatching {
                        pm.getApplicationInfo(appInfo.packageName, 0).loadLabel(pm).toString()
                    }.getOrElse {
                        appInfo.loadLabel(pm).toString().ifEmpty { appInfo.packageName }
                    }
                    rawList.add(Triple(appInfo.packageName, label, user.id))
                }
            }

            // Sort alphabetically by label, then by userId so clones appear as App #1, App #2...
            rawList.sortWith(compareBy({ it.second.lowercase() }, { it.third }))

            val perPkgCounter = HashMap<String, Int>()
            val tiles = rawList.map { (pkg, label, uid) ->
                val count = (perPkgCounter[pkg] ?: 0) + 1
                perPkgCounter[pkg] = count
                ClonedAppTile(
                    packageName = pkg,
                    label = label,
                    userId = uid,
                    cloneNumber = count
                )
            }

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                clonesAdapter.update(tiles)
                if (tiles.isEmpty()) {
                    gvClones.visibility = View.GONE
                    emptyClonesView.visibility = View.VISIBLE
                } else {
                    gvClones.visibility = View.VISIBLE
                    emptyClonesView.visibility = View.GONE
                }
                tvHeaderSubtitle.text = "${tiles.size} clones · Ultra-light"
                updateRamBadge()
            }
        }
    }

    private fun loadHostApps() {
        progressApps.visibility = View.VISIBLE
        bgExecutor.execute {
            val core = BlackBoxCore.get()
            val userIds = core.users.orEmpty().map { it.id }.ifEmpty { listOf(0) }
            val pm = packageManager
            val pkgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(0)
            }

            val loaded = pkgs.mapNotNull { pkgInfo ->
                val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
                val pkg = pkgInfo.packageName
                if (pkg == packageName) return@mapNotNull null
                if (pm.getLaunchIntentForPackage(pkg) == null) return@mapNotNull null

                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

                val count = userIds.count { uid -> core.isInstalled(pkg, uid) }
                HostAppItem(
                    packageName = pkg,
                    label = appInfo.loadLabel(pm).toString(),
                    versionName = pkgInfo.versionName ?: "1.0",
                    clonedCount = count,
                    isSystemApp = isSystem
                )
            }.sortedBy { it.label.lowercase() }

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                allHostApps = loaded
                progressApps.visibility = View.GONE
                filterHostApps()
            }
        }
    }

    private fun filterHostApps() {
        val q = searchQuery.lowercase()
        val filtered = allHostApps.filter { app ->
            val passSystem = showSystemApps || !app.isSystemApp
            val passQuery = q.isEmpty() ||
                app.label.lowercase().contains(q) ||
                app.packageName.lowercase().contains(q)
            passSystem && passQuery
        }
        hostAdapter.update(filtered)
    }

    private fun cloneApp(item: HostAppItem) {
        if (isBusy) return
        setBusy(true, "Cloning ${item.label}...")
        bgExecutor.execute {
            val core = BlackBoxCore.get()
            val existingUsers = core.users.orEmpty().map { it.id }.sorted()
            val freeExisting = existingUsers.firstOrNull { !core.isInstalled(item.packageName, it) }
            val targetUserId = if (freeExisting != null) {
                freeExisting
            } else {
                val nextId = (existingUsers.maxOrNull() ?: -1) + 1
                core.createUser(nextId)
                nextId
            }

            val cloneNum = existingUsers.count { core.isInstalled(item.packageName, it) } + 1
            val res = core.installPackageAsUser(item.packageName, targetUserId)

            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                setBusy(false)
                if (res.success) {
                    Toast.makeText(
                        this@MainActivity,
                        "${item.label} #$cloneNum added",
                        Toast.LENGTH_SHORT
                    ).show()
                    switchTab(clonesTab = true)
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        res.msg ?: "Failed to clone ${item.label}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun launchClone(tile: ClonedAppTile) {
        if (isBusy) return
        setBusy(true, "Opening ${tile.label} #${tile.cloneNumber}...")
        bgExecutor.execute {
            val ok = BlackBoxCore.get().launchApk(tile.packageName, tile.userId)
            mainHandler.post {
                if (isFinishing || isDestroyed) return@post
                setBusy(false)
                if (!ok) {
                    Toast.makeText(
                        this@MainActivity,
                        "Could not open ${tile.label}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun showCloneActions(tile: ClonedAppTile) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_virtual_app_actions, null)
        dialog.setContentView(view)

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setGravity(Gravity.BOTTOM)
            setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
        }

        val ivIcon = view.findViewById<ImageView>(R.id.ivActionIcon)
        val tvTitle = view.findViewById<TextView>(R.id.tvActionTitle)
        val tvSub = view.findViewById<TextView>(R.id.tvActionSub)
        val btnCloneAgain = view.findViewById<TextView>(R.id.actionCloneAgain)

        tvTitle.text = "${tile.label} #${tile.cloneNumber}"
        tvSub.text = tile.packageName
        iconCache.bindPackageIcon(ivIcon, tile.packageName)
        btnCloneAgain.text = "Clone Again (#${tile.cloneNumber + 1})"

        view.findViewById<View>(R.id.actionOpen).setOnClickListener {
            dialog.dismiss()
            launchClone(tile)
        }

        btnCloneAgain.setOnClickListener {
            dialog.dismiss()
            cloneApp(
                HostAppItem(
                    packageName = tile.packageName,
                    label = tile.label,
                    versionName = "",
                    clonedCount = tile.cloneNumber,
                    isSystemApp = false
                )
            )
        }

        view.findViewById<View>(R.id.actionStop).setOnClickListener {
            dialog.dismiss()
            bgExecutor.execute {
                BlackBoxCore.get().stopPackage(tile.packageName, tile.userId)
                mainHandler.post {
                    Toast.makeText(this@MainActivity, "Stopped ${tile.label} #${tile.cloneNumber}", Toast.LENGTH_SHORT).show()
                    updateRamBadge()
                }
            }
        }

        view.findViewById<View>(R.id.actionClear).setOnClickListener {
            dialog.dismiss()
            bgExecutor.execute {
                BlackBoxCore.get().clearPackage(tile.packageName, tile.userId)
                mainHandler.post {
                    Toast.makeText(this@MainActivity, "Cleared data for ${tile.label} #${tile.cloneNumber}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        view.findViewById<View>(R.id.actionRemove).setOnClickListener {
            dialog.dismiss()
            bgExecutor.execute {
                BlackBoxCore.get().uninstallPackageAsUser(tile.packageName, tile.userId)
                mainHandler.post {
                    Toast.makeText(this@MainActivity, "Removed ${tile.label} #${tile.cloneNumber}", Toast.LENGTH_SHORT).show()
                    refreshClones()
                }
            }
        }

        dialog.show()
    }

    private inner class ClonesGridAdapter : BaseAdapter() {
        private var items: List<ClonedAppTile> = emptyList()
        private val inflater = LayoutInflater.from(this@MainActivity)

        fun update(newItems: List<ClonedAppTile>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getCount(): Int = items.size
        override fun getItem(position: Int): ClonedAppTile = items[position]
        override fun getItemId(position: Int): Long =
            ("${items[position].userId}:${items[position].packageName}").hashCode().toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: inflater.inflate(R.layout.item_virtual_app, parent, false).also {
                it.tag = CloneHolder(
                    it.findViewById(R.id.ivAppIcon),
                    it.findViewById(R.id.tvAppLabel),
                    it.findViewById(R.id.tvCloneBadge)
                )
            }
            val holder = view.tag as CloneHolder
            val item = items[position]
            holder.label.text = item.label
            holder.badge.text = "#${item.cloneNumber}"
            iconCache.bindPackageIcon(holder.icon, item.packageName)
            return view
        }
    }

    private class CloneHolder(
        val icon: ImageView,
        val label: TextView,
        val badge: TextView
    )

    private inner class HostListAdapter : BaseAdapter() {
        private var items: List<HostAppItem> = emptyList()
        private val inflater = LayoutInflater.from(this@MainActivity)

        fun update(newItems: List<HostAppItem>) {
            items = newItems
            notifyDataSetChanged()
        }

        override fun getCount(): Int = items.size
        override fun getItem(position: Int): HostAppItem = items[position]
        override fun getItemId(position: Int): Long = items[position].packageName.hashCode().toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: inflater.inflate(R.layout.item_host_app, parent, false).also {
                it.tag = HostHolder(
                    it.findViewById(R.id.ivAppIcon),
                    it.findViewById(R.id.tvAppLabel),
                    it.findViewById(R.id.tvAppMeta),
                    it.findViewById(R.id.tvCloneAction)
                )
            }
            val holder = view.tag as HostHolder
            val item = items[position]
            holder.label.text = item.label
            holder.meta.text = "${item.packageName} · v${item.versionName}"
            iconCache.bindPackageIcon(holder.icon, item.packageName)

            if (item.clonedCount > 0) {
                holder.action.text = "${item.clonedCount}x · + #${item.clonedCount + 1}"
                holder.action.setBackgroundResource(R.drawable.bg_badge_emerald)
                holder.action.setTextColor(getColor(R.color.accent_emerald))
            } else {
                holder.action.text = "+ Clone"
                holder.action.setBackgroundResource(R.drawable.bg_badge_indigo)
                holder.action.setTextColor(getColor(R.color.accent_indigo))
            }
            return view
        }
    }

    private class HostHolder(
        val icon: ImageView,
        val label: TextView,
        val meta: TextView,
        val action: TextView
    )
}
