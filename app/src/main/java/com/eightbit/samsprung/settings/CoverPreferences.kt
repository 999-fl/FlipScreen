/*
 * ====================================================================
 * Copyright (c) 2021-2023 AbandonedCart.  All rights reserved.
 *
 * See https://github.com/SamSprung/.github/blob/main/LICENSE#L5
 * ====================================================================
 *
 * The license and distribution terms for any publicly available version or
 * derivative of this code cannot be changed.  i.e. this code cannot simply be
 * copied and put under another distribution license
 * [including the GNU Public License.] Content not subject to these terms is
 * subject to to the terms and conditions of the Apache License, Version 2.0.
 */

package com.eightbit.samsprung.settings

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.*
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.drawable.ColorDrawable
import android.icu.text.DecimalFormatSymbols
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
import android.provider.MediaStore
import android.provider.Settings
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.*
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.webkit.MimeTypeMap
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatImageView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.core.content.ContextCompat
import androidx.core.graphics.blue
import androidx.core.graphics.green
import androidx.core.graphics.red
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.eightbit.content.ScaledContext
import com.eightbit.io.Debug
import com.eightbit.material.IconifiedSnackbar
import com.eightbit.os.Version
import com.eightbit.pm.PackageRetriever
import com.eightbit.samsprung.*
import com.eightbit.samsprung.update.UpdateManager
import com.google.android.material.color.MaterialColors
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.tabs.TabLayout
import eightbitlab.com.blurview.BlurView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.fastscroll.FastScrollerBuilder
import java.io.*

private val Number.toPx get() = TypedValue.applyDimension(
    TypedValue.COMPLEX_UNIT_DIP, this.toFloat(), Resources.getSystem().displayMetrics
).toInt()

@SuppressLint("UseSwitchCompatOrMaterialCode")
class CoverPreferences : AppCompatActivity() {

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences(Preferences.prefsValue, MODE_PRIVATE)
    }

    private lateinit var coordinator: CoordinatorLayout
    private var updateManager : UpdateManager? = null

    private var mainSwitch: Switch? = null
    private var accessibility: Switch? = null
    private var optimization: Switch? = null
    private var notifications: Switch? = null
    private var statistics: Switch? = null
    private var keyboard: Switch? = null
    private lateinit var settingsTabs: TabLayout
    private lateinit var settingsPages: List<View>

    private lateinit var hiddenList: RecyclerView

    private val donationManager = DonationManager(this)

    @SuppressLint("ClickableViewAccessibility", "InflateParams")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        supportActionBar?.setBackgroundDrawable(ColorDrawable(
            MaterialColors.getColor(window.decorView, R.attr.colorSecondaryVariant)
        ))
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        setTheme(R.style.Theme_SecondScreen)
        setContentView(R.layout.preferences_layout)

        val componentName = ComponentName(applicationContext, NotificationReceiver::class.java)
        packageManager.setComponentEnabledSetting(componentName,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP
        )
        packageManager.setComponentEnabledSetting(componentName,
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP
        )

        donationManager.retrieveDonationMenu()

        coordinator = findViewById(R.id.coordinator)
        findViewById<BlurView>(R.id.blurContainer).setupWith(coordinator)
            .setFrameClearDrawable(coordinator.background)
            .setBlurRadius(10f).setBlurAutoUpdate(true)

        findViewById<TextView>(R.id.build_info).text =
            getString(R.string.build_hash, BuildConfig.COMMIT)
        findViewById<LinearLayout>(R.id.build_layout).setOnClickListener { openWiki() }
        findViewById<View>(R.id.wiki_link).setOnClickListener { openWiki() }

        settingsTabs = findViewById(R.id.settings_tabs)
        settingsPages = listOf(
            findViewById(R.id.home_page),
            findViewById(R.id.appearance_page),
            findViewById(R.id.apps_page),
            findViewById(R.id.gestures_page),
            findViewById(R.id.system_page)
        )
        val tabLabels = listOf(
            R.string.settings_tab_home,
            R.string.settings_tab_appearance,
            R.string.settings_tab_apps,
            R.string.settings_tab_gestures,
            R.string.settings_tab_system
        ).map { getString(it) }
        tabLabels.forEachIndexed { index, label ->
            val labelView = TextView(this).apply {
                text = label
                textSize = 9f
                isSingleLine = true
                gravity = Gravity.CENTER
                contentDescription = label
                setPadding(0, 0, 0, 0)
            }
            settingsTabs.addTab(
                settingsTabs.newTab().setCustomView(labelView).setContentDescription(label),
                false
            )
        }
        settingsTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                showSettingsPage(tab.position)
                prefs.edit().putInt(Preferences.prefSettingsTab, tab.position).apply()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        settingsTabs.getTabAt(
            prefs.getInt(Preferences.prefSettingsTab, 0).coerceIn(settingsPages.indices)
        )?.select()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                finish()
            }
        })

        val googlePlay = findViewById<LinearLayout>(R.id.button_donate)
        googlePlay.setOnClickListener { donationManager.onSendDonationClicked() }

        findViewById<LinearLayout>(R.id.logcat).setOnClickListener {
            if (updateManager?.hasPendingUpdate() == true) {
                IconifiedSnackbar(this).buildTickerBar(
                    getString(R.string.update_service, getString(R.string.app_name))
                ).show()
                return@setOnClickListener
            }
            try {
                Debug(this).captureLogcat(isDeviceSecure())
            } catch (e: IOException) {
                e.message?.let {
                    IconifiedSnackbar(this).buildSnackbar(it, Snackbar.LENGTH_SHORT).show()
                }
            }
        }

        notifications = findViewById(R.id.notifications_switch)
        notifications?.isChecked = hasNotificationListener()
        notifications?.isClickable = false
        findViewById<LinearLayout>(R.id.notifications).setOnClickListener {
            notificationLauncher.launch(Intent(
                Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
            ))
        }

        statistics = findViewById(R.id.usage_switch)
        statistics?.isChecked = hasUsageStatistics()
        statistics?.isClickable = false
        findViewById<LinearLayout>(R.id.usage_layout).setOnClickListener {
            usageLauncher.launch(Intent(
                Settings.ACTION_USAGE_ACCESS_SETTINGS
            ))
        }

        optimization = findViewById(R.id.optimization_switch)
        optimization?.isChecked = ignoreBatteryOptimization()
        optimization?.isClickable = false
        findViewById<LinearLayout>(R.id.optimization).setOnClickListener {
            try {
                optimizationLauncher.launch(Intent(
                    Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS,
                    Uri.parse("package:$packageName")
                ))
            } catch (_: ActivityNotFoundException) {
                optimizationLauncher.launch(Intent(
                    Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
                ))
            }
        }

        accessibility = findViewById(R.id.accessibility_switch)
        accessibility?.isChecked = hasAccessibility()
        accessibility?.isClickable = false
        findViewById<LinearLayout>(R.id.accessibility).setOnClickListener {
            if (accessibility?.isChecked == true) {
                accessibilityLauncher.launch(
                    Intent(
                        Settings.ACTION_ACCESSIBILITY_SETTINGS
                    )
                )
            } else {
                AlertDialog.Builder(this)
                    .setMessage(R.string.accessibility_directions)
                    .setPositiveButton(R.string.button_confirm) { dialog, _ ->
                        accessibilityLauncher.launch(Intent(
                            Settings.ACTION_ACCESSIBILITY_SETTINGS
                        ))
                        dialog.dismiss()
                    }
                    .setNegativeButton(R.string.button_cancel) { dialog, _ ->
                        accessibility?.isChecked = false
                        dialog.dismiss()
                    }.show()
            }
        }
        accessibility?.isGone = BuildConfig.GOOGLE_PLAY

        findViewById<LinearLayout>(R.id.voice_layout).setOnClickListener {
            requestVoice.launch(Manifest.permission.RECORD_AUDIO)
        }
        toggleVoiceIcon(hasPermission(Manifest.permission.RECORD_AUDIO))

        keyboard = findViewById(R.id.keyboard_switch)
        keyboard?.isClickable = false
        keyboard?.isChecked = hasKeyboardInstalled()
        findViewById<LinearLayout>(R.id.keyboard_layout).setOnClickListener {
            try {
                val playIntent = Intent(Intent.ACTION_VIEW, Uri.parse(
                    "market://details?id=" + BuildConfig.APPLICATION_ID + ".ime"
                ))
                playIntent.setPackage("com.android.vending")
                keyboardLauncher.launch(playIntent)
            } catch (_: ActivityNotFoundException) {
                keyboardLauncher.launch(Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://play.google.com/store/apps/details?id="
                                + BuildConfig.APPLICATION_ID + ".ime"
                )))
            }
        }

        val color = prefs.getInt(Preferences.prefColors, Color.rgb(255, 255, 255))

        val colorRedBar = findViewById<SeekBar>(R.id.color_red_bar)
        colorRedBar.progress = color.red

        colorRedBar.progressTintList = ColorStateList
            .valueOf(Color.rgb(colorRedBar.progress, 0,0))

        val colorGreenBar = findViewById<SeekBar>(R.id.color_green_bar)
        colorGreenBar.progress = color.green

        colorGreenBar.progressTintList = ColorStateList
            .valueOf(Color.rgb(0, colorGreenBar.progress, 0))

        val colorBlueBar = findViewById<SeekBar>(R.id.color_blue_bar)
        colorBlueBar.progress = color.blue

        colorBlueBar.progressTintList = ColorStateList
            .valueOf(Color.rgb(0, 0, colorBlueBar.progress))

        val alphaFloat = prefs.getFloat(Preferences.prefAlphas, 1f)
        val alphaPreview = findViewById<View>(R.id.alpha_preview)
        val colorAlphaBar = findViewById<SeekBar>(R.id.color_alpha_bar)
        alphaPreview.setBackgroundColor(color)
        alphaPreview.alpha = alphaFloat
        colorAlphaBar.progress = (alphaFloat * 100).toInt()

        val colorComposite = findViewById<View>(R.id.color_composite)
        colorComposite.setBackgroundColor(color)
        colorComposite.contentDescription = getString(R.string.color_theme)

        colorRedBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val newColor = Color.rgb(
                    progress,
                    colorGreenBar.progress,
                    colorBlueBar.progress
                )
                with(prefs.edit()) {
                    putInt(Preferences.prefColors, newColor)
                    apply()
                }
                colorComposite.setBackgroundColor(newColor)
                alphaPreview.setBackgroundColor(newColor)
                colorRedBar.progressTintList = ColorStateList
                    .valueOf(Color.rgb(progress, 0, 0))
            }

            override fun onStartTrackingTouch(seek: SeekBar) { }

            override fun onStopTrackingTouch(seek: SeekBar) { }
        })

        colorGreenBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val newColor = Color.rgb(
                    colorRedBar.progress,
                    progress,
                    colorBlueBar.progress
                )
                with(prefs.edit()) {
                    putInt(Preferences.prefColors, newColor)
                    apply()
                }
                colorComposite.setBackgroundColor(newColor)
                alphaPreview.setBackgroundColor(newColor)
                colorGreenBar.progressTintList = ColorStateList
                    .valueOf(Color.rgb(0, progress, 0))
            }

            override fun onStartTrackingTouch(seek: SeekBar) { }

            override fun onStopTrackingTouch(seek: SeekBar) { }
        })

        colorBlueBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val newColor = Color.rgb(
                    colorRedBar.progress,
                    colorGreenBar.progress,
                    progress
                )
                with(prefs.edit()) {
                    putInt(Preferences.prefColors, newColor)
                    apply()
                }
                colorComposite.setBackgroundColor(newColor)
                alphaPreview.setBackgroundColor(newColor)
                colorBlueBar.progressTintList = ColorStateList
                    .valueOf(Color.rgb(0, 0, progress))
            }

            override fun onStartTrackingTouch(seek: SeekBar) { }

            override fun onStopTrackingTouch(seek: SeekBar) { }
        })

        colorAlphaBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val alpha = progress.toFloat() / 100
                with(prefs.edit()) {
                    putFloat(Preferences.prefAlphas, alpha)
                    apply()
                }
                alphaPreview.alpha = alpha
            }

            override fun onStartTrackingTouch(seek: SeekBar) { }

            override fun onStopTrackingTouch(seek: SeekBar) { }
        })

        val placementBar = findViewById<SeekBar>(R.id.placement_bar)
        placementBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                with(prefs.edit()) {
                    putInt(Preferences.prefShifts, progress)
                    apply()
                }
            }

            override fun onStartTrackingTouch(seek: SeekBar) { }

            override fun onStopTrackingTouch(seek: SeekBar) { }
        })
        placementBar.progress = prefs.getInt(Preferences.prefShifts, 2)

        findViewById<Spinner>(R.id.theme_spinner).apply {
            adapter = ArrayAdapter(
                this@CoverPreferences, android.R.layout.simple_spinner_item,
                resources.getStringArray(R.array.theme_options)
            ).apply {
                setDropDownViewResource(R.layout.dropdown_item_1)
            }
            setSelection(prefs.getInt(Preferences.prefThemes, 0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?, view: View?, position: Int, id: Long
                ) {
                    (getChildAt(0) as? TextView)?.setTextColor(Color.BLACK)
                    with(prefs.edit()) {
                        putInt(Preferences.prefThemes, position)
                        apply()
                    }
                    (application as SamSprung).setThemePreference()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        configureQuickToggleSwitches()

        val fabSize = findViewById<Switch>(R.id.fab_size_switch)
        fabSize.isChecked = prefs.getBoolean(Preferences.prefTapper, false)
        fabSize.setOnCheckedChangeListener { _, isChecked ->
            with(prefs.edit()) {
                putBoolean(Preferences.prefTapper, isChecked)
                apply()
            }
        }
        findViewById<LinearLayout>(R.id.fab_size).setOnClickListener {
            fabSize.isChecked = !fabSize.isChecked
        }

        val clockSwitch = findViewById<Switch>(R.id.clock_switch)
        clockSwitch.isChecked = prefs.getBoolean(Preferences.prefClockVisible, true)
        clockSwitch.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(Preferences.prefClockVisible, isChecked).apply()
        }
        findViewById<View>(R.id.clock_setting_row).setOnClickListener {
            clockSwitch.isChecked = !clockSwitch.isChecked
        }

        val dateSwitch = findViewById<Switch>(R.id.date_switch)
        dateSwitch.isChecked = prefs.getBoolean(Preferences.prefDateVisible, true)
        dateSwitch.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(Preferences.prefDateVisible, isChecked).apply()
        }
        findViewById<View>(R.id.date_setting_row).setOnClickListener {
            dateSwitch.isChecked = !dateSwitch.isChecked
        }

        findViewById<Spinner>(R.id.clock_style_spinner).apply {
            adapter = ArrayAdapter(
                this@CoverPreferences, android.R.layout.simple_spinner_item,
                resources.getStringArray(R.array.clock_style_options)
            ).apply {
                setDropDownViewResource(R.layout.dropdown_item_1)
            }
            setSelection(prefs.getInt(Preferences.prefClockStyle, 0).coerceIn(0, 2))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?, view: View?, position: Int, id: Long
                ) {
                    prefs.edit().putInt(Preferences.prefClockStyle, position).apply()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        findViewById<Spinner>(R.id.date_style_spinner).apply {
            adapter = ArrayAdapter(
                this@CoverPreferences, android.R.layout.simple_spinner_item,
                resources.getStringArray(R.array.date_style_options)
            ).apply {
                setDropDownViewResource(R.layout.dropdown_item_1)
            }
            setSelection(prefs.getInt(Preferences.prefDateStyle, 0).coerceIn(0, 2))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?, view: View?, position: Int, id: Long
                ) {
                    prefs.edit().putInt(Preferences.prefDateStyle, position).apply()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        val homeGridSwitch = findViewById<Switch>(R.id.home_grid_switch)
        val homeColumnsRow = findViewById<View>(R.id.home_columns_row)
        homeGridSwitch.isChecked = prefs.getBoolean(Preferences.prefHomeGrid, true)
        homeColumnsRow.isVisible = homeGridSwitch.isChecked
        homeGridSwitch.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(Preferences.prefHomeGrid, isChecked).apply()
            homeColumnsRow.isVisible = isChecked
        }
        findViewById<View>(R.id.home_grid_row).setOnClickListener {
            homeGridSwitch.isChecked = !homeGridSwitch.isChecked
        }

        val homeColumnsBar = findViewById<SeekBar>(R.id.home_columns_bar)
        val homeColumnsText = findViewById<TextView>(R.id.home_columns_text)
        homeColumnsBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                homeColumnsText.text = getString(R.string.home_columns, progress.toString())
                if (fromUser) prefs.edit()
                    .putInt(Preferences.prefHomeColumns, progress).apply()
            }

            override fun onStartTrackingTouch(seek: SeekBar) {}
            override fun onStopTrackingTouch(seek: SeekBar) {}
        })
        homeColumnsBar.progress =
            prefs.getInt(Preferences.prefHomeColumns, 3).coerceIn(2, 4)

        val iconSizeBar = findViewById<SeekBar>(R.id.icon_size_bar)
        val iconSizeText = findViewById<TextView>(R.id.icon_size_text)
        iconSizeBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                iconSizeText.text = getString(R.string.icon_size, progress.toString())
                if (fromUser) prefs.edit().putInt(Preferences.prefIconSize, progress).apply()
            }

            override fun onStartTrackingTouch(seek: SeekBar) {}
            override fun onStopTrackingTouch(seek: SeekBar) {}
        })
        iconSizeBar.progress = prefs.getInt(Preferences.prefIconSize, 40).coerceIn(24, 48)

        val labelsSwitch = findViewById<Switch>(R.id.show_labels_switch)
        labelsSwitch.isChecked = prefs.getBoolean(Preferences.prefShowLabels, true)
        labelsSwitch.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(Preferences.prefShowLabels, isChecked).apply()
        }
        findViewById<View>(R.id.show_labels_row).setOnClickListener {
            labelsSwitch.isChecked = !labelsSwitch.isChecked
        }

        val gridSpacingBar = findViewById<SeekBar>(R.id.grid_spacing_bar)
        val gridSpacingText = findViewById<TextView>(R.id.grid_spacing_text)
        gridSpacingBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                gridSpacingText.text = getString(R.string.grid_spacing, progress.toString())
                if (fromUser) prefs.edit().putInt(Preferences.prefGridSpacing, progress).apply()
            }

            override fun onStartTrackingTouch(seek: SeekBar) {}
            override fun onStopTrackingTouch(seek: SeekBar) {}
        })
        gridSpacingBar.progress = prefs.getInt(Preferences.prefGridSpacing, 4).coerceIn(0, 12)

        val labelSizeBar = findViewById<SeekBar>(R.id.label_size_bar)
        val labelSizeText = findViewById<TextView>(R.id.label_size_text)
        labelSizeBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                labelSizeText.text = getString(R.string.label_size, progress.toString())
                if (fromUser) prefs.edit().putInt(Preferences.prefLabelSize, progress).apply()
            }

            override fun onStartTrackingTouch(seek: SeekBar) {}
            override fun onStopTrackingTouch(seek: SeekBar) {}
        })
        labelSizeBar.progress = prefs.getInt(Preferences.prefLabelSize, 12).coerceIn(10, 18)

        val vibration = findViewById<Switch>(R.id.vibration_switch)
        vibration.isChecked = prefs.getBoolean(Preferences.prefReacts, true)
        vibration.setOnCheckedChangeListener { _, isChecked ->
            with(prefs.edit()) {
                putBoolean(Preferences.prefReacts, isChecked)
                apply()
            }
        }
        findViewById<LinearLayout>(R.id.vibration).setOnClickListener {
            vibration.isChecked = !vibration.isChecked
        }

        val gestures = findViewById<Switch>(R.id.gestures_switch)
        gestures.isChecked = prefs.getBoolean(Preferences.prefSlider, true)
        gestures.setOnCheckedChangeListener { _, isChecked ->
            with(prefs.edit()) {
                putBoolean(Preferences.prefSlider, isChecked)
                apply()
            }
        }
        findViewById<LinearLayout>(R.id.gestures).setOnClickListener {
            gestures.isChecked = !gestures.isChecked
        }

        findViewById<Spinner>(R.id.viewpager_spinner).apply {
            adapter = ArrayAdapter(
                this@CoverPreferences, android.R.layout.simple_spinner_item,
                resources.getStringArray(R.array.pageTransformers)
            ).apply {
                setDropDownViewResource(R.layout.dropdown_item_1)
            }
            setSelection(prefs.getInt(Preferences.prefPaging, 0))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: AdapterView<*>?, view: View?, position: Int, id: Long
                ) {
                    (getChildAt(0) as? TextView)?.setTextColor(Color.BLACK)
                    with(prefs.edit()) {
                        putInt(Preferences.prefPaging, position)
                        apply()
                    }
                }

                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }

        val lengthBar = findViewById<SeekBar>(R.id.length_bar)
        lengthBar.max = if (Debug.isOppoDevice) 3 else 6
        val lengthText = findViewById<TextView>(R.id.length_text)
        lengthBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                with(prefs.edit()) {
                    putInt(Preferences.prefLength, progress)
                    apply()
                }
                val textLength = (if (lengthBar.progress < lengthBar.max) lengthBar.progress else
                    DecimalFormatSymbols.getInstance().infinity).toString()
                setSuperscriptText(lengthText, R.string.options_length, textLength)
            }

            override fun onStartTrackingTouch(seek: SeekBar) { }

            override fun onStopTrackingTouch(seek: SeekBar) { }
        })
        lengthBar.progress = prefs.getInt(Preferences.prefLength, 6)
        val textLength = (if (lengthBar.progress < 6) lengthBar.progress else
            DecimalFormatSymbols.getInstance().infinity).toString()
        setSuperscriptText(lengthText, R.string.options_length, textLength)

        val search = findViewById<Switch>(R.id.search_switch)
        search.setOnCheckedChangeListener { _, isChecked ->
            with(prefs.edit()) {
                putBoolean(Preferences.prefSearch, isChecked && keyboard?.isChecked == true)
                apply()
            }
        }
        search.isChecked = prefs.getBoolean(
            Preferences.prefSearch, keyboard?.isChecked == true
        ) && keyboard?.isChecked == true
        findViewById<LinearLayout>(R.id.search).setOnClickListener {
            search.isChecked = !search.isChecked && keyboard?.isChecked == true
            if (keyboard?.isChecked != true) {
                Toast.makeText(
                    this@CoverPreferences,
                    R.string.keyboard_missing, Toast.LENGTH_SHORT
                ).show()
            }
        }

        findViewById<LinearLayout>(R.id.wallpaper_layout).setOnClickListener {
            onPickImage.launch(arrayOf("image/*"))
        }
        findViewById<LinearLayout>(R.id.wallpaper_layout).setOnLongClickListener {
            val background = File(filesDir, "wallpaper.png")
            if (background.exists()) background.delete()
            val animated = File(filesDir, "wallpaper.gif")
            if (animated.exists()) animated.delete()
            Toast.makeText(this@CoverPreferences,
                R.string.wallpaper_cleared, Toast.LENGTH_SHORT).show()
            return@setOnLongClickListener true
        }

        val radius = findViewById<Switch>(R.id.radius_switch)
        radius.isChecked = prefs.getBoolean(Preferences.prefRadius, true)
        radius.setOnCheckedChangeListener { _, isChecked ->
            with(prefs.edit()) {
                putBoolean(Preferences.prefRadius, isChecked)
                apply()
            }
        }
        findViewById<LinearLayout>(R.id.radius).setOnClickListener {
            radius.isChecked = !radius.isChecked
        }

        val timeoutBar = findViewById<SeekBar>(R.id.timeout_bar)
        val timeoutText = findViewById<TextView>(R.id.timeout_text)
        timeoutBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                with(prefs.edit()) {
                    putInt(Preferences.prefDelays, progress)
                    apply()
                }
                val textDelay = (if (timeoutBar.progress > 4) timeoutBar.progress else
                    DecimalFormatSymbols.getInstance().infinity).toString()
                setSuperscriptText(timeoutText, R.string.options_timeout, textDelay)
            }

            override fun onStartTrackingTouch(seek: SeekBar) { }

            override fun onStopTrackingTouch(seek: SeekBar) { }
        })
        timeoutBar.progress = prefs.getInt(Preferences.prefDelays, 5)
        val textDelay = (if (timeoutBar.progress > 4) timeoutBar.progress else
            DecimalFormatSymbols.getInstance().infinity).toString()
        setSuperscriptText(timeoutText, R.string.options_timeout, textDelay)

        val drawerGridSwitch = findViewById<Switch>(R.id.swapViewType)
        drawerGridSwitch.isChecked = prefs.getBoolean(Preferences.prefLayout, true)
        drawerGridSwitch.setOnCheckedChangeListener { _, isChecked ->
            with (prefs.edit()) {
                putBoolean(Preferences.prefLayout, isChecked)
                apply()
            }
        }

        val recentSortSwitch = findViewById<Switch>(R.id.recent_sort_switch)
        recentSortSwitch.isChecked = prefs.getBoolean(Preferences.prefRecentSort, true)
        recentSortSwitch.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean(Preferences.prefRecentSort, isChecked).apply()
        }

        val dismissBar = findViewById<SeekBar>(R.id.dismiss_bar)
        val dismissText = findViewById<TextView>(R.id.dismiss_text)
        dismissBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seek: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                with(prefs.edit()) {
                    putInt(Preferences.prefSnooze, progress * 10)
                    apply()
                }
                dismissText.text = getString(
                    R.string.options_dismiss, (dismissBar.progress * 10).toString()
                )
            }

            override fun onStartTrackingTouch(seek: SeekBar) { }

            override fun onStopTrackingTouch(seek: SeekBar) { }
        })
        dismissBar.progress = prefs.getInt(Preferences.prefSnooze, 30) / 10
        dismissText.text = getString(
            R.string.options_dismiss, (dismissBar.progress * 10).toString()
        )

        CoroutineScope(Dispatchers.IO).launch {
            val packageRetriever = PackageRetriever(this@CoverPreferences)
            val packages = packageRetriever.getPackageList()
            for (installed in packages) {
                if (installed.resolvePackageName == "apps.ijp.coveros") {
                    withContext(Dispatchers.Main) {
                        val compatDialog = AlertDialog.Builder(this@CoverPreferences)
                            .setMessage(getString(R.string.incompatibility_warning))
                            .setPositiveButton(R.string.button_uninstall) { dialog, _ ->
                                try {
                                    startActivity(Intent(Intent.ACTION_DELETE).setData(
                                        Uri.parse("package:apps.ijp.coveros")
                                    ))
                                    dialog.dismiss()
                                } catch (_: Exception) { }
                            }
                            .setNegativeButton(R.string.button_disable) { dialog, _ ->
                                startActivity(Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:apps.ijp.coveros")
                                ))
                                dialog.dismiss()
                            }.create()
                        compatDialog.setCancelable(false)
                        compatDialog.show()
                    }
                }
            }
            withContext(Dispatchers.Main) {
                hiddenList = findViewById<RecyclerView>(R.id.app_toggle_list).apply {
                    layoutManager = LinearLayoutManager(this@CoverPreferences)
                    addItemDecoration(DividerItemDecoration(
                        this@CoverPreferences, DividerItemDecoration.VERTICAL
                    ))
                    adapter = FilteredAppsAdapter(packageManager, packages, prefs)
                    FastScrollerBuilder(this).build().setPadding(0, (-4).toPx,0,0)
                }
            }
        }

    }

    private fun setAnimatedUpdateNotice() {
        CoroutineScope(Dispatchers.Main).launch {
            val buildIcon = findViewById<AppCompatImageView>(R.id.build_icon)
            buildIcon.setImageDrawable(ContextCompat.getDrawable(
                this@CoverPreferences, R.drawable.ic_software_update_24))
            val buildInfo = findViewById<TextView>(R.id.build_info)
            val colorStateList = buildInfo.textColors
            buildInfo.setTextColor(Color.RED)
            val anim: Animation = AlphaAnimation(0.2f, 1.0f)
            anim.duration = 500
            anim.repeatMode = Animation.REVERSE
            anim.repeatCount = Animation.INFINITE
            buildInfo.startAnimation(anim)
            findViewById<LinearLayout>(R.id.build_layout).setOnClickListener {
                buildIcon.setImageDrawable(ContextCompat.getDrawable(
                    this@CoverPreferences, R.drawable.ic_github_octocat_24dp))
                anim.cancel()
                buildInfo.setTextColor(colorStateList)
                updateManager?.onUpdateRequested()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private val requestWallpaper = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        var isStorageEnabled = false
        permissions.entries.forEach {
            if (!Version.isTiramisu || it.key == Manifest.permission.READ_MEDIA_IMAGES) {
                isStorageEnabled = it.value
            }
        }
        if (isStorageEnabled) {
            CoroutineScope(Dispatchers.Main).launch {
                try {
                    coordinator.background = try {
                        WallpaperManager.getInstance(this@CoverPreferences).drawable
                    } catch (_: SecurityException) {
                        WallpaperManager.getInstance(this@CoverPreferences).peekDrawable()
                    }
                } catch (_: SecurityException) { }
            }
        }
    }

    private fun saveAnimatedImage(sourceUri: Uri) {
        val background = File(filesDir, "wallpaper.png")
        if (background.exists()) background.delete()
        CoroutineScope(Dispatchers.IO).launch(Dispatchers.IO) {
            val destinationFilename = File(filesDir, "wallpaper.gif")
            try {
                contentResolver.openInputStream(sourceUri).use { stream ->
                    FileOutputStream(destinationFilename, false).use {
                        stream?.copyTo(it)
                    }
                }
            } catch (e: IOException) {
                e.printStackTrace()
            }
        }
    }

    private fun saveStaticImage(sourceUri: Uri) {
        val animated = File(filesDir, "wallpaper.gif")
        if (animated.exists()) animated.delete()
        CoroutineScope(Dispatchers.IO).launch(Dispatchers.IO) {
            val source: ImageDecoder.Source = ImageDecoder.createSource(
                this@CoverPreferences.contentResolver, sourceUri
            )
            val bitmap: Bitmap = ImageDecoder.decodeBitmap(source)
            var rotation = -1
            val background = File(filesDir, "wallpaper.png")
            contentResolver.query(
                sourceUri, arrayOf(MediaStore.Images.ImageColumns.ORIENTATION),
                null, null, null
            ).use {
                if (it?.count == 1) {
                    it.moveToFirst()
                    rotation = it.getInt(0)
                }
                if (rotation > 0) {
                    val matrix = Matrix()
                    matrix.postRotate(rotation.toFloat())
                    background.writeBitmap(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width,
                        bitmap.height, matrix, true), Bitmap.CompressFormat.PNG, 100)
                } else {
                    background.writeBitmap(bitmap, Bitmap.CompressFormat.PNG, 100)
                }
            }
        }
    }

    private val onPickImage = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { document: Uri? ->
        document?.let {
            contentResolver.takePersistableUriPermission(document, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            contentResolver.takePersistableUriPermission(document, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val extension: String? = when {
                document.scheme == ContentResolver.SCHEME_CONTENT -> {
                    MimeTypeMap.getSingleton().getExtensionFromMimeType(
                        contentResolver.getType(document)
                    )
                } null != document.path -> {
                    MimeTypeMap.getFileExtensionFromUrl(
                        Uri.fromFile(File(document.path!!)).toString()
                    )
                } else -> {
                    null
                }
            }
            if (extension.equals("gif", true))
                saveAnimatedImage(document)
            else
                saveStaticImage(document)
        }
    }

    private fun toggleVoiceIcon(isEnabled: Boolean) {
        findViewById<AppCompatImageView>(R.id.voice_button).setImageResource(
            if (isEnabled)
                R.drawable.ic_record_voice_over_24dp
            else
                R.drawable.ic_voice_over_off_24dp
        )
    }

    private val requestVoice = registerForActivityResult(
        ActivityResultContracts.RequestPermission()) { toggleVoiceIcon(it) }

    @SuppressLint("MissingPermission")
    private val requestBluetooth = registerForActivityResult(
        ActivityResultContracts.RequestPermission()) {
        if (!it) prefs.edit().putBoolean("toggle_bluetooth", false).apply()
        findViewById<Switch>(R.id.quick_bluetooth_switch).isChecked =
            it && prefs.getBoolean("toggle_bluetooth", false)
    }

    private val requestNotification = registerForActivityResult(
        ActivityResultContracts.RequestPermission()) {  }

    private val overlayLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) {
        if (null != mainSwitch) {
            mainSwitch?.isChecked = Settings.canDrawOverlays(applicationContext)
            if (Version.isTiramisu && mainSwitch?.isChecked == true) {
                requestNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            try {
                ScaledContext(this).cover().run {
                    startForegroundService(Intent(this, OnBroadcastService::class.java))
                }
            } catch (_: IllegalArgumentException) {
                Toast.makeText(
                    this@CoverPreferences, R.string.display_unavailable, Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private val usageLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) {
        val packageRetriever = PackageRetriever(this)
        CoroutineScope(Dispatchers.IO).launch {
            val packages = packageRetriever.getPackageList()
            withContext(Dispatchers.Main) {
                if (!this@CoverPreferences::hiddenList.isInitialized) return@withContext
                val adapter = hiddenList.adapter as FilteredAppsAdapter
                adapter.setPackages(packages)
                adapter.notifyDataSetChanged()
            }
        }
        statistics?.isChecked = hasUsageStatistics()
    }

    private val optimizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) {
        optimization?.isChecked = ignoreBatteryOptimization()
    }

    private val accessibilityLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) {
        accessibility?.isChecked = hasAccessibility()
    }

    private val keyboardLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) {
        keyboard?.isChecked = hasKeyboardInstalled()
    }

    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) {
        notifications?.isChecked = hasNotificationListener()
    }

    private val requestWidgets = registerForActivityResult(
        ActivityResultContracts.RequestPermission()) {
        if (!it) prefs.edit().putBoolean("toggle_widgets", false).apply()
        findViewById<Switch>(R.id.quick_widgets_switch).isChecked =
            prefs.getBoolean("toggle_widgets", false)
    }

    private fun configureQuickToggleSwitches() {
        listOf(
            R.id.quick_wifi_switch to ("toggle_wifi" to true),
            R.id.quick_nfc_switch to ("toggle_nfc" to true),
            R.id.quick_sound_switch to ("toggle_sound" to true),
            R.id.quick_dnd_switch to ("toggle_dnd" to true),
            R.id.quick_torch_switch to ("toggle_torch" to true)
        ).forEach { (id, setting) ->
            findViewById<Switch>(id).apply {
                isChecked = prefs.getBoolean(setting.first, setting.second)
                setOnCheckedChangeListener { _, isChecked ->
                    prefs.edit().putBoolean(setting.first, isChecked).apply()
                }
            }
        }

        if (Version.isSnowCone &&
            (Version.isTiramisu || !hasPermission(Manifest.permission.BLUETOOTH_CONNECT))
        ) {
            prefs.edit().putBoolean("toggle_bluetooth", false).apply()
        }
        findViewById<Switch>(R.id.quick_bluetooth_switch).apply {
            isChecked = prefs.getBoolean("toggle_bluetooth", true)
            setOnCheckedChangeListener { _, isChecked ->
                if (isChecked && Version.isTiramisu) {
                    Toast.makeText(
                        this@CoverPreferences, R.string.tiramisu_bluetooth, Toast.LENGTH_SHORT
                    ).show()
                    this.isChecked = false
                    return@setOnCheckedChangeListener
                }
                prefs.edit().putBoolean("toggle_bluetooth", isChecked).apply()
                if (isChecked && Version.isSnowCone) {
                    requestBluetooth.launch(Manifest.permission.BLUETOOTH_CONNECT)
                }
            }
        }

        findViewById<Switch>(R.id.quick_widgets_switch).apply {
            isChecked = prefs.getBoolean("toggle_widgets", false)
            setOnCheckedChangeListener { _, isChecked ->
                prefs.edit().putBoolean("toggle_widgets", isChecked).apply()
                if (isChecked) requestWidgets.launch(Manifest.permission.BIND_APPWIDGET)
            }
        }
    }

    fun openWiki() {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://samsprung.github.io/launcher/")))
    }

    private fun showSettingsPage(position: Int) {
        settingsPages.forEachIndexed { index, page ->
            page.isVisible = index == position
        }
        settingsTabs.getTabAt(position)?.customView?.let { tabView ->
            (tabView as? TextView)?.setTextColor(
                MaterialColors.getColor(tabView, R.attr.colorPrimary)
            )
        }
        settingsTabs.tabCount.let { count ->
            for (index in 0 until count) {
                if (index != position) {
                    (settingsTabs.getTabAt(index)?.customView as? TextView)?.setTextColor(
                        MaterialColors.getColor(
                            settingsTabs, android.R.attr.textColorSecondary
                        )
                    )
                }
            }
        }
    }

    private fun setSuperscriptText(view: TextView, resource: Int, value: String) {
        val text = SpannableStringBuilder(getString(resource, value))
        text.setSpan(
            RelativeSizeSpan(0.75f),
            text.length - value.length - 1, text.length,
            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
        )
        view.text = text
    }

    private fun isDeviceSecure(): Boolean {
        return with (getSystemService(KEYGUARD_SERVICE) as KeyguardManager) { isDeviceSecure }
    }

    private fun hasPermission(permission: String) : Boolean {
        return ContextCompat.checkSelfPermission(
            this@CoverPreferences, permission
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun ignoreBatteryOptimization(): Boolean {
        return with (getSystemService(POWER_SERVICE) as PowerManager) {
            isIgnoringBatteryOptimizations(packageName)
        }
    }

    private fun hasAccessibility(): Boolean {
        if (BuildConfig.GOOGLE_PLAY) return false
        val serviceString = Settings.Secure.getString(contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        )
        return serviceString?.contains(packageName
                + File.separator + AccessibilityObserver::class.java.name) == true
    }

    private fun hasNotificationListener(): Boolean {
        val myNotificationListenerComponentName = ComponentName(
            applicationContext, NotificationReceiver::class.java)
        val enabledListeners = Settings.Secure.getString(
            contentResolver, "enabled_notification_listeners")
        if (null == enabledListeners || enabledListeners.isEmpty()) return false
        return enabledListeners.split(":").map {
            ComponentName.unflattenFromString(it)
        }.any {componentName->
            myNotificationListenerComponentName == componentName
        }
    }

    private fun hasUsageStatistics() : Boolean {
        try {
            with (getSystemService(APP_OPS_SERVICE) as AppOpsManager) {
                unsafeCheckOp("android:get_usage_stats", Process.myUid(), packageName).run {
                    if (this == AppOpsManager.MODE_ALLOWED) return true
                }
            }
        } catch (_: SecurityException) { }
        return false
    }

    private fun hasKeyboardInstalled(): Boolean {
        return try {
            packageManager.getPackageInfo(BuildConfig.APPLICATION_ID + ".ime", 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    val updateLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()) {
        if (packageManager.canRequestPackageInstalls())
            updateManager?.requestUpdateJSON()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.cover_settings_menu, menu)
        val actionSwitch: MenuItem = menu.findItem(R.id.switch_action_bar)
        actionSwitch.setActionView(R.layout.configure_switch)
        mainSwitch = menu.findItem(R.id.switch_action_bar).actionView?.findViewById(R.id.switch2)
        mainSwitch?.isChecked = Settings.canDrawOverlays(applicationContext)
        if (Version.isTiramisu && mainSwitch?.isChecked == true) {
            requestNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        mainSwitch?.setOnClickListener {
            overlayLauncher.launch(Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            ))
        }
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    override fun onStart() {
        super.onStart()

        try {
            ScaledContext(this).cover().run {
                startForegroundService(Intent(this, OnBroadcastService::class.java))
            }
        } catch (_: IllegalArgumentException) {
            Toast.makeText(
                this@CoverPreferences, R.string.display_unavailable, Toast.LENGTH_SHORT
            ).show()
        }
        requestWallpaper.launch(
            if (Version.isTiramisu) {
                arrayOf(
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO
                )
            } else {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        )

        updateManager = UpdateManager(this@CoverPreferences)
        updateManager?.setUpdateListener(object: UpdateManager.UpdateListener {
            override fun onUpdateFound() {
                setAnimatedUpdateNotice()
            }
        })
    }

    private fun File.writeBitmap(bitmap: Bitmap, format: Bitmap.CompressFormat, quality: Int) {
        outputStream().use { out ->
            bitmap.compress(format, quality, out)
            out.flush()
        }
    }
}
