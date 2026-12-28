package com.chillbroz.huskychat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableString;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.method.PasswordTransformationMethod;
import android.text.method.SingleLineTransformationMethod;
import android.text.style.CharacterStyle;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.text.util.Linkify;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.TouchDelegate;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.view.ViewTreeObserver;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.ViewCompat;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.window.OnBackInvokedDispatcher;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;

public final class MainActivity extends Activity {
    private static final int WA_TEAL = 0xff00a884;
    // White button labels need a darker surface than the accent color.
    private static final int PRIMARY_BUTTON = 0xff008069;
    private static final int WA_TEAL_DARK = 0xff0b141a;
    private static final int WA_TEAL_LIGHT = 0xff202c33;
    private static final int WA_WALLPAPER = 0xff0b141a;
    private static final int WA_OUTGOING = 0xff005c4b;
    private static final int WA_INCOMING = 0xff202c33;
    private static final int WA_EVENT_PILL = 0xff182229;
    private static final int WA_INK = 0xffe9edef;
    private static final int WA_MUTED = 0xff8696a0;
    private static final int WA_DIVIDER = 0xff1f2c34;
    private static final int WA_DANGER = 0xfff15c6d;
    private static final int WA_FAB = 0xff25d366;
    private static final int WHITE = Color.WHITE;
    private static final int[] AVATAR_COLORS = {
        0xff008069, 0xff128c7e, 0xff215bb4, 0xff6b5dde, 0xffc2410c, 0xff0f766e, 0xff7c3aed
    };
    private static final String[] REACTIONS = {"👍", "❤️", "😂", "😮", "😢", "🎉"};

    private static final String[][] EMOJI_CATS = {
        {"Smileys", "😀😃😄😁😆😅😂🤣🥹😊😇🙂😉😍🥰😘😋😛😜🤪😎🥳🤩😏😒😔😢😭😤😡😱🤔🫡🤗🤭😴😷🤒🤯🤠"},
        {"People", "👋🤚🖐️✋👌🤌🤏✌️🤞🫰🤟🤘🤙👈👉👆👇👍👎✊👊👏🙌🫶🙏✍️💪👀🧠👦👧🧑👨👩"},
        {"Animals", "🐶🐱🐭🐹🐰🦊🐻🐼🐨🐯🦁🐮🐷🐸🐵🙈🙉🙊🐔🐧🐦🦆🦉🐺🐴🦄🐝🦋🐢🐍🐙🐬🐳🦈🐊"},
        {"Food", "🍏🍎🍊🍋🍌🍉🍇🍓🍒🍑🥭🍍🥝🍅🥑🥦🌶️🌽🥕🥐🍞🧀🥚🍔🍟🍕🌮🌯🍜🍣🍰🎂🍩🍪☕🍺🥂"},
        {"Travel", "🚗🚕🚌🏎️🚓🚑🚒🚲🛵🏍️✈️🚀🛸⛵🚢🏠🏡🏢🏥🏫🏰🗽🗼🌍🌙⭐☀️🌈⚡🔥💧🌊"},
        {"Symbols", "❤️🧡💛💚💙💜🖤🤍💔❤️‍🔥💕💞💓💗💖💘💝💯💢💥💫✅❌⚠️❓❗🎵🎶🔔🔒🔑🎉🎊🏆"}
    };

    private final ExecutorService requests = Executors.newCachedThreadPool();
    private final Handler main = new Handler(Looper.getMainLooper());
    private HuskyApi api;
    private PolicyDocuments policies;

    private LinearLayout root;
    private TextView status;
    private TextView roomTitle;
    private TextView roomAvatar;
    private TextView roomSubtitle;
    private ProgressBar roomLoadingBar;
    private View[] roomLoadingControls;
    private TextView topUsernameBtn;
    private View settingsActionBtn;
    private TextView mutedBanner;
    private LinearLayout replyBanner;
    private TextView replyBannerText;
    private ScrollView thread;
    private LinearLayout messages;
    private RoomSearch roomSearch;
    private FrameLayout chatFrame;
    private Runnable closePeopleMenu;
    private LinearLayout chatTopBar;
    private View regularChatHeader;
    private View selectionHeader;
    private View selectionPicker;
    private MessageBubble selectedBubble;
    private boolean openingRoom;
    private boolean joiningRoom;
    private EditText composer;
    private ScrollView mentionPicker;
    private LinearLayout mentionChoices;
    private List<String> visibleMentions = List.of();
    private int completedMentionCursor = -1;
    private final Runnable updateMentions = this::showMentionSuggestions;
    private Button sendButton;

    // Inline WhatsApp-style Emoji / GIF / Sticker drawer
    private LinearLayout pickerDrawer;
    private LinearLayout pickerBody;
    private EditText mediaSearchInput;
    private LinearLayout mediaSearchRow;
    private String activePickerMode = "emoji"; // "emoji", "gif", "sticker"
    private int activeEmojiCat = 0;
    private String cachedGiphyKey = "";

    private static final int DEFAULT_AVATAR_COUNT = 12;
    private static final String[] ACCOUNT_AVATARS = {
        "🐺", "🐼", "🦊", "🐯", "🐸", "🐨", "🐙", "🚀", "🌟", "🎧", "👾", "🐧",
        "🐶", "🐱", "🐰", "🐻", "🦁", "🐵", "🦉", "🦆",
        "🦄", "🦋", "🐝", "🐢", "🐬", "🐳", "🦈", "🐲",
        "🌈", "🌙", "☀", "⚡", "❄", "🔥", "🍀", "🌻",
        "🎮", "🎨", "🎸", "⚽"
    };

    private boolean isDarkMode() {
        String mode = getPreferences(MODE_PRIVATE).getString("theme_mode", "dark");
        if ("light".equals(mode)) return false;
        if ("system".equals(mode)) {
            int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return night == Configuration.UI_MODE_NIGHT_YES;
        }
        return true;
    }

    private int cHome() { return isDarkMode() ? 0xff0b1014 : Color.WHITE; }
    private int cHomeSearch() { return isDarkMode() ? 0xff23282c : 0xfff0f2f5; }
    private int cHomeMuted() { return isDarkMode() ? 0xffadb5bb : 0xff52616b; }
    private int cNavPill() { return isDarkMode() ? 0xff073e30 : 0xffd6f9d9; }
    private int cNavIcon() { return isDarkMode() ? 0xffb5ffca : 0xff075e45; }

    private int cBg() { return isDarkMode() ? 0xff0b141a : 0xffefeae2; }
    private int cBar() { return isDarkMode() ? 0xff0b141a : 0xff008069; }
    private int cCard() { return isDarkMode() ? 0xff202c33 : Color.WHITE; }
    private int cOutgoing() { return isDarkMode() ? 0xff005c4b : 0xffd9fdd3; }
    private int cEvent() { return isDarkMode() ? 0xff182229 : 0xffe1f3fb; }
    private int cInk() { return isDarkMode() ? 0xffe9edef : 0xff111b21; }
    private int cMuted() { return isDarkMode() ? 0xffc2ccd2 : 0xff4d5d67; }
    private int cDivider() { return isDarkMode() ? 0xff1f2c34 : 0xffe9edef; }
    private int cHeaderSub() { return isDarkMode() ? 0xffc2ccd2 : 0xffd9fdd3; }
    private int cAccent() { return isDarkMode() ? 0xff4adba8 : 0xff006b55; }
    private int cDanger() { return isDarkMode() ? 0xffffa5ae : 0xffa32438; }
    private int cDangerSurface() { return isDarkMode() ? 0xff401d26 : 0xfffff2f2; }
    private int cLink() { return isDarkMode() ? 0xff8ed5ff : 0xff005a8d; }

    private String userAvatar = "";
    private String username = "";
    private boolean signedInAccount;
    private String roomId;
    private String screenshotRoomId;
    private String developerCaptureProfile;
    private int developerCaptureAttempt;
    private String roomTimingKey;
    private long roomTimingExpiresAt;
    private int roomTimingSamples;
    private final List<String> roomTimingLog = new ArrayList<>();
    private String roomAdminKey = "";
    private String myRole = "member";
    private boolean amCreator;
    private String myDisplayName = "";
    private long replyToId = 0;
    private String rendered = "";
    private final List<TextView> dayLabels = new ArrayList<>();
    private final Map<Long, View> messageViews = new HashMap<>();
    private final Map<Long, String> messageViewKeys = new HashMap<>();
    private final Map<String, List<PendingMessage>> pendingMessages = new HashMap<>();
    private final Map<PendingMessage, View> pendingViews = new HashMap<>();
    private String pendingRoomKey;
    private boolean supportsSendRetry;
    private boolean sending;
    private long messageMutationVersion;
    private JSONObject currentThread;
    private View olderMessagesButton;
    private long olderMessagesBefore;
    private JSONArray cachedRooms = new JSONArray();
    private String roomFilter = "";
    private int activeRoomTab = 0; // 0 = All Rooms, 1 = My Rooms, 2 = Archived
    private long lastArchiveTapMs = 0;
    private String pendingSharedText = "";
    private String pendingNotificationRoom = "";
    private boolean busy;
    private boolean refreshing;
    private boolean visible;
    private boolean destroyed;
    private Runnable screenBack;
    private AnimatorSet screenTransition;
    private boolean roomsVisible;
    private boolean appUnlocked;
    private boolean wasBackgrounded;
    private static final int REQ_RINGTONE = 901;
    private final Set<Long> notificationMessageIds = new HashSet<>();
    private boolean notificationBaselineReady;
    private Ringtone foregroundAlert;
    private boolean checkedUpdates;
    private int viewVersion;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (roomId == null || !appUnlocked) return;
            boolean pushRegistered = HuskyPush.registered(MainActivity.this, roomId);
            if (!visible && pushRegistered) return;
            refreshChat();
            main.postDelayed(this, visible ? (pushRegistered ? 20000 : 4000) : 30000);
        }
    };

    private static boolean isEmulator() {
        return Build.FINGERPRINT.startsWith("generic")
            || Build.FINGERPRINT.startsWith("unknown")
            || Build.MODEL.contains("google_sdk")
            || Build.MODEL.contains("Emulator")
            || Build.MODEL.contains("Android SDK built for x86")
            || Build.HARDWARE.contains("ranchu")
            || Build.HARDWARE.contains("goldfish")
            || Build.PRODUCT.contains("sdk_gphone");
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        policies = new PolicyDocuments(this);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);
        }
        getPreferences(MODE_PRIVATE).edit().remove("adult_18_confirmed").apply();
        handleIncomingIntent(getIntent());
        if (isAppLockEnabled() && !appUnlocked) {
            showAppLockScreen(() -> {
                appUnlocked = true;
                openHusky();
                ensureNotificationPermission(false);
                checkForUpdates(true);
            });
        } else {
            appUnlocked = true;
            openHusky();
            ensureNotificationPermission(false);
            checkForUpdates(true);
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_RINGTONE && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            getPreferences(MODE_PRIVATE).edit()
                .putString("notif_sound_uri", uri == null ? "" : uri.toString())
                .putInt("notif_sound_generation", getPreferences(MODE_PRIVATE).getInt("notif_sound_generation", 0) + 1)
                .apply();
            ensureMessageChannel();
            if (uri != null) playNotificationSound();
            toast(uri == null ? "Notification sound set to Silent." : "Notification sound updated.");
        }
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent != null && intent.hasExtra("notification_room")) {
            String code = intent.getStringExtra("notification_room");
            intent.removeExtra("notification_room");
            if (code != null && code.matches("[A-Z0-9]{6}")) {
                pendingNotificationRoom = code;
                openPendingNotificationRoom();
            }
        }
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String shared = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (shared == null) {
            CharSequence cs = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
            shared = cs == null ? "" : cs.toString();
        }
        shared = shared.trim();
        if (shared.isEmpty()) return;
        if (shared.length() > 255) shared = shared.substring(0, 255);
        pendingSharedText = shared;
        if (roomId != null && composer != null && appUnlocked && visible) {
            applySharedText();
        } else if (roomsVisible && appUnlocked) {
            toast("Choose a room to send the shared text.");
        }
    }

    private void applySharedText() {
        if (pendingSharedText.isEmpty()) return;
        String shared = pendingSharedText;
        pendingSharedText = "";
        if (composer.getText().length() == 0) {
            composer.setText(shared);
            composer.setSelection(composer.length());
            toast("Shared text ready to send.");
            return;
        }
        EditText draft = composer;
        roomAwareDialog()
            .setTitle("Replace your draft?")
            .setMessage("You already have an unsent message in this room.")
            .setNegativeButton("Keep draft", null)
            .setPositiveButton("Replace", (dialog, which) -> {
                if (composer != draft || roomId == null || !appUnlocked) return;
                draft.setText(shared);
                draft.setSelection(draft.length());
            })
            .show();
    }

    private boolean openPendingNotificationRoom() {
        if (pendingNotificationRoom.isEmpty() || busy || destroyed || !visible || !appUnlocked
                || api == null || (!roomsVisible && roomId == null)) return false;
        String code = pendingNotificationRoom;
        pendingNotificationRoom = "";
        if (code.equals(roomId)) return false;
        joinRoom(code, "", signedInAccount ? username : "");
        return true;
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
        HuskyPush.visibleRoom = !appUnlocked || roomId == null ? "" : roomId;
        HuskyPush.visibleListener = code -> main.post(() -> {
            if (visible && appUnlocked && code.equals(roomId)) refreshChat();
            else if (visible && appUnlocked && roomsVisible) renderRoomsList();
        });
        if (wasBackgrounded && isAppLockEnabled()) {
            wasBackgrounded = false;
            if (appUnlocked) lockCurrentScreen();
            return;
        }
        wasBackgrounded = false;
        if (openPendingNotificationRoom()) return;
        if (appUnlocked && roomId != null && composer != null) applySharedText();
        scheduleRefresh();
        if (appUnlocked && api != null && roomsVisible && root != null) fetchRooms();
    }

    private void lockCurrentScreen() {
        if (closePeopleMenu != null) closePeopleMenu.run();
        finishScreenTransition();
        if (openingRoom) {
            showRooms();
        } else if (joiningRoom) {
            joiningRoom = false;
            busy = false;
        }
        ViewGroup content = findViewById(android.R.id.content);
        View previous = content.getChildAt(0);
        LinearLayout previousRoot = root;
        TextView previousStatus = status;
        Runnable previousBack = screenBack;
        boolean wasRoomsVisible = roomsVisible;
        appUnlocked = false;
        HuskyPush.visibleRoom = "";
        main.removeCallbacks(refresh);
        showAppLockScreen(() -> {
            if (appUnlocked) return;
            appUnlocked = true;
            if (previous == null) {
                openHusky();
                return;
            }
            root = previousRoot;
            status = previousStatus;
            screenBack = previousBack;
            roomsVisible = wasRoomsVisible;
            viewVersion++;
            setContentView(previous);
            previous.requestApplyInsets();
            HuskyPush.visibleRoom = roomId == null ? "" : roomId;
            if (openPendingNotificationRoom()) return;
            if (roomId != null && composer != null) applySharedText();
            scheduleRefresh();
            if (roomsVisible) fetchRooms();
        });
    }

    @Override protected void onStop() {
        navigation.reset();
        developerCaptureAttempt++;
        developerCaptureProfile = null;
        roomTimingKey = null;
        if (screenshotRoomId != null) {
            screenshotRoomId = null;
            setChatCaptureProtected(roomId != null || openingRoom);
        }
        visible = false;
        HuskyPush.visibleRoom = "";
        HuskyPush.visibleListener = null;
        wasBackgrounded = true;
        if (roomId == null || HuskyPush.registered(this, roomId)) main.removeCallbacks(refresh);
        super.onStop();
    }

    @Override protected void onDestroy() {
        destroyed = true;
        main.removeCallbacksAndMessages(null);
        if (foregroundAlert != null) foregroundAlert.stop();
        requests.shutdownNow();
        super.onDestroy();
    }

    private final ChatNavigation navigation = new ChatNavigation();

    // Legacy system Back and the Android 13+ dispatcher share one handler.
    // API 33+ already registers OnBackInvokedCallback in onCreate. This handles older devices.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        navigateBack();
    }

    private void navigateBack() {
        if (!appUnlocked) {
            if (!moveTaskToBack(false)) finish();
            return;
        }
        if (openingRoom) {
            navigation.back(true, SystemClock.elapsedRealtime());
            showRooms();
            return;
        }
        if (closePeopleMenu != null) {
            closePeopleMenu.run();
            return;
        }
        if (screenBack != null) {
            if (!busy) screenBack.run();
            return;
        }
        if (selectedBubble != null) {
            clearMessageSelection();
            return;
        }
        if (roomSearch != null) {
            roomSearch.close();
            return;
        }
        if (pickerDrawer != null && pickerDrawer.getVisibility() == View.VISIBLE) {
            pickerDrawer.setVisibility(View.GONE);
            return;
        }
        if (roomId != null || roomsVisible) {
            switch (navigation.back(roomId != null, SystemClock.elapsedRealtime())) {
                case ROOMS -> {
                    busy = false;
                    leaveRoom(false);
                }
                case PROMPT -> toast("Press back again to exit");
                case MINIMIZE -> moveTaskToBack(true);
                case IGNORE -> { }
            }
            return;
        }
        if (busy) return;
        if (!moveTaskToBack(false)) finish();
    }

    private void openHusky() {
        if (busy) return;
        try {
            api = new HuskyApi(this, BuildConfig.BACKEND_URL);
        } catch (IllegalArgumentException error) {
            simpleScreen("Husky", "Connection unavailable");
            showConnectionProblem("This build is missing a valid Husky server address.");
            return;
        }
        if (!api.hasSavedSession()) {
            showAccountOptions();
            return;
        }
        simpleScreen("Husky", "");
        runSilent(() -> api.request("GET", "account", null), data -> {
            JSONObject account = data.optJSONObject("account");
            if (account == null) {
                signedInAccount = false;
                if (hasGuestAccepted()) showRooms();
                else showAccountOptions();
            } else {
                signedIn(account);
            }
        }, error -> showConnectionProblem(errorMessage(error)));
    }

    private void showConnectionProblem(String message) {
        status.setText(message);
        root.addView(waButton("Retry", true, this::openHusky));
        root.addView(space(8));
        root.addView(waButton("Privacy & safety", false, this::showPolicyMenu));
    }

    private boolean hasGuestAccepted() {
        return policies.version().equals(getPreferences(MODE_PRIVATE).getString("terms:guest", ""));
    }

    private void showAccountOptions() {
        username = "";
        signedInAccount = false;
        LinearLayout brand = row();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_husky);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams logoSize = new LinearLayout.LayoutParams(dp(44), dp(44));
        logoSize.rightMargin = dp(12);
        brand.addView(logo, logoSize);
        TextView title = label("Husky", 32, WHITE, true);
        title.setAccessibilityHeading(true);
        brand.addView(title);
        simpleScreen(brand, "");
        status.setVisibility(View.GONE);

        LinearLayout intro = column();
        intro.setPadding(dp(18), dp(18), dp(18), dp(16));
        intro.addView(label("Start a room. Bring your people.", 20, cInk(), true));
        intro.addView(space(8));
        intro.addView(label("Share an invite link or room code and chat in real time. Rooms expire on a timer you choose.", 15, cMuted()));
        intro.addView(space(8));
        intro.addView(waButton("Take a tour", false, this::showTutorial));
        root.addView(intro);

        LinearLayout webAndPrivacy = column();
        webAndPrivacy.setGravity(Gravity.CENTER);
        webAndPrivacy.setPadding(dp(18), dp(8), dp(18), dp(16));
        webAndPrivacy.addView(waButton("Open Husky on the web", false, () -> openInBrowser(api.host() + "/")),
            new LinearLayout.LayoutParams(-2, -2));
        webAndPrivacy.addView(space(8));
        TextView screenshotNotice = label("Screenshots are blocked inside chat rooms to protect conversations.", 14, cMuted());
        screenshotNotice.setGravity(Gravity.CENTER);
        webAndPrivacy.addView(screenshotNotice);
        root.addView(webAndPrivacy, new LinearLayout.LayoutParams(-1, -2, 1));

        LinearLayout card = column();
        card.setBackground(shape(cCard(), 16));
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        Button guest = waButton("Continue as Guest", true, this::continueAsGuest);
        guest.setMinHeight(dp(56));
        guest.setTextSize(17);
        card.addView(guest, new LinearLayout.LayoutParams(-1, -2));
        card.addView(space(12));
        card.addView(waButton("Create account", false, () -> showAuth(true, this::showAccountOptions)));
        card.addView(space(8));
        card.addView(waButton("Sign in", false, () -> showAuth(false, this::showAccountOptions)));
        card.addView(space(8));
        card.addView(waButton("Sign in with Google", false, this::googleSignIn));
        card.addView(space(8));
        card.addView(label("Sign in to keep your username across devices.", 14, cMuted()));
        root.addView(card);

        TextView notice = policyAgreementNotice("By continuing");
        notice.setPadding(dp(18), 0, dp(18), 0);
        root.addView(space(14));
        root.addView(notice);
    }

    private TextView policyAgreementNotice(String action) {
        String terms = "Terms & Community Rules";
        String privacy = "Privacy Policy";
        SpannableStringBuilder agreement = new SpannableStringBuilder(
            action + ", you agree to Husky’s " + terms + " and acknowledge the " + privacy + ".");
        addPolicyLink(agreement, terms, PolicyDocuments.Page.TERMS);
        addPolicyLink(agreement, privacy, PolicyDocuments.Page.PRIVACY);
        TextView notice = label("", 14, cMuted());
        notice.setText(agreement);
        notice.setLinkTextColor(cLink());
        notice.setMovementMethod(LinkMovementMethod.getInstance());
        return notice;
    }

    private void addPolicyLink(SpannableStringBuilder text, String label, PolicyDocuments.Page policy) {
        int start = text.toString().indexOf(label);
        text.setSpan(new ClickableSpan() {
            @Override public void onClick(View view) {
                showPolicy(policy);
            }
        }, start, start + label.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void continueAsGuest() {
        username = "";
        signedInAccount = false;
        savePolicyAcceptance("");
        showRooms();
    }

    private void showAuth(boolean signup, Runnable back) {
        String title = signup ? "Create account" : "Sign in";
        String detail = signup ? "Keep the same username everywhere" : "Use your Husky username or email";
        LinearLayout form;
        if (back == null) {
            if (busy) return;
            form = openScreen(title, detail);
            status = label("", 13, cDanger());
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            form.addView(status);
        } else {
            simpleScreen(title, detail);
            screenBack = back;
            form = root;
        }

        LinearLayout card = column();
        card.setBackground(shape(cCard(), 16));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));

        EditText name = field(signup ? "Username (3–24 chars)" : "Username or email", InputType.TYPE_CLASS_TEXT, signup ? 24 : 254);
        card.addView(name);
        EditText email = field("Email address", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 254);
        if (signup) card.addView(email);
        EditText password = field("Password", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 128);
        card.addView(password);

        card.addView(space(8));
        card.addView(policyAgreementNotice(signup ? "By creating an account" : "By signing in"));

        card.addView(space(12));
        card.addView(waButton(signup ? "Create account" : "Sign in", true, () -> {
            String handle = value(name);
            if (signup && (!handle.matches("[A-Za-z0-9_]{3,24}") || value(email).isEmpty())) {
                status.setText("Enter an email and a username with 3–24 letters, numbers, or underscores.");
                return;
            }
            String secret = password.getText().toString();
            if (handle.isEmpty() || secret.isEmpty() || (signup && secret.length() < 8)) {
                status.setText(signup ? "Use a password with at least 8 characters." : "Enter your username or email and password.");
                return;
            }
            JSONObject body = json("username", handle, "email", value(email), "password", secret);
            run(() -> api.request("POST", signup ? "account/signup" : "account/login", body), data -> {
                JSONObject account = data.optJSONObject("account");
                if (account == null) status.setText("The server did not return an account.");
                else {
                    savePolicyAcceptance(account.optString("username"));
                    signedIn(account);
                }
            }, this::showError);
        }));
        card.addView(space(8));
        if (back != null) card.addView(waButton("Back", false, this::navigateBack));
        form.addView(card);
    }

    private void googleSignIn() {
        run(() -> api.request("GET", "account/google", null), challenge -> {
            if (!challenge.optBoolean("enabled")) {
                toast("Google sign-in is unavailable on this server.");
                return;
            }
            int screen = viewVersion;
            var option = new com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption.Builder(
                challenge.optString("clientId")).setNonce(challenge.optString("nonce")).build();
            var request = new androidx.credentials.GetCredentialRequest.Builder()
                .addCredentialOption(option).build();
            androidx.credentials.CredentialManager.create(this).getCredentialAsync(this, request,
                new CancellationSignal(), getMainExecutor(), new androidx.credentials.CredentialManagerCallback<
                    androidx.credentials.GetCredentialResponse, androidx.credentials.exceptions.GetCredentialException>() {
                @Override public void onResult(androidx.credentials.GetCredentialResponse result) {
                    if (destroyed) return;
                    try {
                        String token = com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
                            .createFrom(result.getCredential().getData()).getIdToken();
                        JSONObject body = json("idToken", token, "issued", challenge.optLong("issued"));
                        run(() -> api.request("POST", "account/google", body),
                            data -> {
                                JSONObject account = data.optJSONObject("account");
                                if (account == null) toast("The server did not return an account.");
                                else signedIn(account);
                            }, MainActivity.this::showErrorToast);
                    } catch (Exception error) {
                        toast("Could not read your Google account. Try again.");
                    }
                }
                @Override public void onError(androidx.credentials.exceptions.GetCredentialException error) {
                    if (destroyed || screen != viewVersion ||
                        error instanceof androidx.credentials.exceptions.GetCredentialCancellationException) return;
                    if (error instanceof androidx.credentials.exceptions.NoCredentialException) {
                        toast("Add a Google account on this device or sign in with a password.");
                    } else {
                        toast("Google sign-in failed. Check Google Play services or use your password.");
                    }
                }
            });
        }, this::showErrorToast);
    }

    private void signedIn(JSONObject account) {
        username = account.optString("username");
        userAvatar = account.optString("avatar", "");
        signedInAccount = !username.isEmpty();
        if (policies.version().equals(getPreferences(MODE_PRIVATE).getString("terms:" + accountKey(), ""))) {
            showRooms();
        } else showUpdatedTerms();
    }

    private String accountKey() {
        return accountKey(username);
    }

    private String accountKey(String handle) {
        return api.host() + "|" + (handle == null || handle.isEmpty() ? "guest" : handle.toLowerCase(Locale.ROOT));
    }

    private void savePolicyAcceptance(String handle) {
        String key = (handle == null || handle.isEmpty()) ? "terms:guest" : "terms:" + accountKey(handle);
        getPreferences(MODE_PRIVATE).edit().putString(key, policies.version()).apply();
    }

    private void showUpdatedTerms() {
        simpleScreen("Husky", "");
        screenBack = this::signOut;
        LinearLayout card = column();
        card.setBackground(shape(cCard(), 16));
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.addView(label("Review the current terms", 20, cInk(), true));
        card.addView(space(8));
        card.addView(policyAgreementNotice("By continuing"));
        card.addView(space(12));
        card.addView(waButton("Agree & continue", true, () -> {
            savePolicyAcceptance(username);
            showRooms();
        }));
        card.addView(space(8));
        card.addView(waButton("Sign out", false, this::signOut));
        root.addView(card);
    }


    // =========================================================================
    // WHATSAPP-STYLE CHATS LIST (ACTIVE ROOMS)
    // =========================================================================
    private void showRooms() {
        roomsVisible=true;
        String profile=accountKey();
        if(!profile.equals(getPreferences(MODE_PRIVATE).getString("room_profile",""))) {
            cachedRooms=new JSONArray();
            getPreferences(MODE_PRIVATE).edit().remove("push_rooms").remove("push_registered_rooms").apply();
        }
        getPreferences(MODE_PRIVATE).edit().putString("room_profile",profile).putString("push_account_key",profile).apply();
        HuskyPush.visibleRoom="";
        clearMessageSelection();
        openingRoom = false;
        joiningRoom = false;
        roomSearch = null;
        pendingRoomKey = null;
        pendingViews.clear();
        screenshotRoomId = null;
        roomId = null;
        roomAdminKey = "";
        myRole = "member";
        amCreator = false;
        replyToId = 0;
        currentThread = null;
        pickerDrawer = null;
        main.removeCallbacks(refresh);
        viewVersion++;
        screenBack = null;
        busy = false;
        hideKeyboard();

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(cHome());

        LinearLayout page = column();
        frame.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout topBar = column();
        topBar.setBackgroundColor(cHome());

        LinearLayout headerRow = row();
        LinearLayout titleCol = column();
        TextView brand = label("Husky", 28, cInk(), true);
        String homeName = signedInAccount ? "@" + username : (myDisplayName.isEmpty() ? "Guest" : myDisplayName);
        TextView sub = label(homeName, 13, cHomeMuted());
        LinearLayout brandRow=row();
        ImageView brandMark=new ImageView(this);brandMark.setImageResource(R.drawable.ic_husky);
        brandMark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams markLp=new LinearLayout.LayoutParams(dp(34),dp(34));markLp.rightMargin=dp(10);
        brandRow.addView(brandMark,markLp);brandRow.addView(brand);
        titleCol.addView(brandRow);
        titleCol.addView(sub);
        headerRow.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        TextView joinPill = label("Join", 14, cAccent(), true);
        joinPill.setBackground(shape(cHomeSearch(), 20));
        joinPill.setMinHeight(dp(44));
        joinPill.setGravity(Gravity.CENTER);
        joinPill.setPadding(dp(14), dp(7), dp(14), dp(7));
        LinearLayout.LayoutParams jpLp = new LinearLayout.LayoutParams(-2, -2);
        jpLp.rightMargin = dp(4);
        jpLp.gravity = Gravity.CENTER_VERTICAL;
        joinPill.setOnClickListener(v -> { if (!busy) showJoinDialog("", false); });
        headerRow.addView(joinPill, jpLp);
        TextView homeMenuBtn = overflowAction(anchor -> {
            PopupMenu menu = new PopupMenu(this, anchor);
            menu.getMenu().add(0, 1, 0, "Settings");
            menu.getMenu().add(0, 2, 1, "Refresh rooms");
            menu.getMenu().add(0, 3, 2, "Open in browser");
            menu.getMenu().add(0, 4, 3, signedInAccount ? "Account" : "Sign in / Sign up");
            menu.getMenu().add(0, 5, 4, "Check for updates");
            menu.getMenu().add(0, 6, 5, "Privacy & safety");
            menu.getMenu().add(0, 9, 6, "Tutorial");
            if (signedInAccount) menu.getMenu().add(0, 7, 7, "Sign out");
            menu.setOnMenuItemClickListener(item -> {
                switch (item.getItemId()) {
                    case 1 -> showSettings();
                    case 2 -> fetchRooms();
                    case 3 -> openInBrowser(api.host() + "/");
                    case 4 -> { if (signedInAccount) showSettings(); else showAccountOptions(); }
                    case 5 -> checkForUpdates(false);
                    case 6 -> showPolicyMenu();
                    case 7 -> signOut();
                    case 9 -> showTutorial();
                }
                return true;
            });
            menu.show();
        });
        homeMenuBtn.setTextSize(30);
        homeMenuBtn.setTextColor(cInk());
        headerRow.addView(homeMenuBtn);
        topBar.addView(headerRow);

        // Inline WhatsApp-style Search Box
        EditText searchInput = field("Search rooms or code",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, 260);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        searchInput.setOnEditorActionListener((view, actionId, event) -> {
            boolean submit = actionId == EditorInfo.IME_ACTION_SEARCH
                || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_UP);
            String entry = view.getText().toString();
            if (!submit || !isDeveloperSearch(entry)) return false;
            view.setText("");
            hideKeyboard();
            boolean measureRoomOpen = entry.startsWith("perf:");
            verifyDeveloperCapture(entry.substring(measureRoomOpen ? 5 : 4), measureRoomOpen);
            return true;
        });
        searchInput.setBackground(shape(cHomeSearch(), 28));
        searchInput.setTextSize(17);
        searchInput.setTextColor(cInk());
        searchInput.setHintTextColor(cHomeMuted());
        searchInput.setMinHeight(dp(52));
        searchInput.setPadding(dp(20), dp(10), dp(20), dp(10));
        android.graphics.drawable.Drawable searchIcon = getDrawable(R.drawable.ic_search_rooms).mutate();
        searchIcon.setTint(cHomeMuted());
        searchIcon.setBounds(0, 0, dp(22), dp(22));
        searchInput.setCompoundDrawablesRelative(searchIcon, null, null, null);
        searchInput.setCompoundDrawablePadding(dp(12));
        ((LinearLayout.LayoutParams) searchInput.getLayoutParams()).topMargin = dp(16);
        searchInput.setText(roomFilter);
        topBar.addView(searchInput);
        page.addView(topBar);

        status = label("", 13, cDanger());
        status.setPadding(dp(16), dp(4), dp(16), dp(2));
        status.setVisibility(View.GONE);
        page.addView(status);

        if (!pendingSharedText.isEmpty()) {
            LinearLayout shareHint = row();
            shareHint.setBackgroundColor(cCard());
            shareHint.setPadding(dp(14), dp(8), dp(10), dp(8));
            TextView hintText = label("Shared text ready — tap a room to send it", 13, cAccent(), true);
            shareHint.addView(hintText, new LinearLayout.LayoutParams(0, -2, 1));
            TextView clearShare = label("✕", 15, cMuted(), true);
            clearShare.setPadding(dp(8), dp(2), dp(8), dp(2));
            clearShare.setOnClickListener(v -> { pendingSharedText = ""; shareHint.setVisibility(View.GONE); });
            shareHint.addView(clearShare);
            page.addView(shareHint);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(8), 0, 0);
        root = column();
        root.setPadding(0, 0, 0, dp(88));
        scroll.addView(root);
        final float[] pullStartY = {-1f};
        scroll.setOnTouchListener((v, ev) -> {
            int action = ev.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pullStartY[0] = scroll.getScrollY() == 0 ? ev.getRawY() : -1f;
            } else if (action == MotionEvent.ACTION_MOVE && pullStartY[0] < 0 && scroll.getScrollY() == 0) {
                pullStartY[0] = ev.getRawY();
            } else if (action == MotionEvent.ACTION_UP && pullStartY[0] >= 0) {
                float dy = ev.getRawY() - pullStartY[0];
                pullStartY[0] = -1f;
                if (scroll.getScrollY() == 0 && dy > dp(72)) {
                    toast("Refreshing rooms…");
                    fetchRooms();
                }
            } else if (action == MotionEvent.ACTION_CANCEL) {
                pullStartY[0] = -1f;
            }
            return false;
        });
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString();
                if (isDeveloperSearch(query)) return;
                roomFilter = query.trim().toLowerCase(Locale.ROOT);
                renderRoomsList();
            }
            @Override public void afterTextChanged(Editable s) {
                boolean developerEntry = isDeveloperSearch(s.toString());
                boolean masked = searchInput.getTransformationMethod() instanceof PasswordTransformationMethod;
                if (developerEntry == masked) return;
                int selection = searchInput.getSelectionEnd();
                searchInput.setTransformationMethod(developerEntry ? PasswordTransformationMethod.getInstance()
                    : SingleLineTransformationMethod.getInstance());
                if (selection >= 0) searchInput.setSelection(Math.min(selection, searchInput.length()));
            }
        });

        // Bottom Navigation: All Rooms | My Rooms | Archived
        LinearLayout bottomNav = row();
        bottomNav.setBackgroundColor(cHome());
        bottomNav.setPadding(dp(6), dp(8), dp(6), dp(8));
        String[] tabNames = {"All rooms", "My rooms", "Archived"};
        TextView[] tabViews = new TextView[3];
        LinearLayout[] tabButtons = new LinearLayout[3];
        ImageView[] tabIcons = new ImageView[3];
        int[] navIcons = {R.drawable.ic_rooms_nav, R.drawable.ic_my_rooms_nav, R.drawable.ic_archive_nav};
        for (int t = 0; t < 3; t++) {
            final int tabIdx = t;
            LinearLayout tabButton = column();
            tabButton.setGravity(Gravity.CENTER);
            tabButton.setMinimumHeight(dp(64));
            tabButton.setContentDescription(tabNames[t]);
            tabButton.setSelected(t == activeRoomTab);
            ImageView icon = new ImageView(this);
            icon.setImageResource(navIcons[t]);
            icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            icon.setPadding(dp(15), dp(4), dp(15), dp(4));
            icon.setImageTintList(ColorStateList.valueOf(t == activeRoomTab ? cNavIcon() : cInk()));
            icon.setBackground(shape(t == activeRoomTab ? cNavPill() : Color.TRANSPARENT, 18));
            tabButton.addView(icon, new LinearLayout.LayoutParams(dp(60), dp(32)));
            TextView tv = label(tabNames[t], 13, cInk(), t == activeRoomTab);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(4), dp(5), dp(4), 0);
            tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            tabButton.addView(tv);
            tabButtons[t] = tabButton;
            tabIcons[t] = icon;
            tabButton.setOnClickListener(v -> {
                if (tabIdx == 2) {
                    long nowMs = System.currentTimeMillis();
                    if (activeRoomTab != 2 && nowMs - lastArchiveTapMs > 450) {
                        lastArchiveTapMs = nowMs;
                        return;
                    }
                    lastArchiveTapMs = 0;
                }
                activeRoomTab = tabIdx;
                for (int k = 0; k < 3; k++) {
                    tabViews[k].setTextColor(cInk());
                    tabButtons[k].setSelected(k == activeRoomTab);
                    tabIcons[k].setImageTintList(ColorStateList.valueOf(k == activeRoomTab ? cNavIcon() : cInk()));
                    tabViews[k].setTypeface(k == activeRoomTab ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                    tabIcons[k].setBackground(shape(k == activeRoomTab ? cNavPill() : Color.TRANSPARENT, 18));
                }
                renderRoomsList();
            });
            tabViews[t] = tv;
            bottomNav.addView(tabButton, new LinearLayout.LayoutParams(0, -2, 1));
        }
        page.addView(bottomNav);

        ImageView fab = new ImageView(this);
        fab.setImageResource(R.drawable.ic_create_room);
        fab.setImageTintList(ColorStateList.valueOf(0xff052e1a));
        fab.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        fab.setPadding(dp(15), dp(15), dp(15), dp(15));
        fab.setContentDescription("Create room");
        fab.setBackground(shape(0xff00d665, 17));
        fab.setElevation(dp(6));
        fab.setOnClickListener(v -> { if (!busy) showCreateRoomDialog(); });
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(dp(58), dp(58), Gravity.BOTTOM | Gravity.END);
        fabLp.setMargins(0, 0, dp(16), dp(96));
        frame.addView(fab, fabLp);

        applyEdgeToEdgeInsets(frame, topBar, 14, 10, 14, 10);
        getWindow().setStatusBarColor(cHome());
        getWindow().setNavigationBarColor(cHome());
        getWindow().getDecorView().setSystemUiVisibility(isDarkMode() ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        setBaseScreen(frame);
        setChatCaptureProtected(false);
        frame.requestApplyInsets();
        if (!openPendingNotificationRoom()) {
            if (cachedRooms.length() > 0) renderRoomsList();
            fetchRooms();
        }
    }

    private void fetchRooms() {
        runSilent(() -> api.request("GET", "rooms", null), data -> {
            cachedRooms = data.optJSONArray("rooms");
            if (cachedRooms == null) cachedRooms = new JSONArray();
            for(int i=0;i<cachedRooms.length();i++){
                JSONObject row=cachedRooms.optJSONObject(i);if(row==null)continue;
                RoomState.reconcile(this,row);
            }
            HuskyPush.sync(this,api);
            status.setVisibility(View.GONE);
            renderRoomsList();
        }, error -> {
            status.setVisibility(View.VISIBLE);
            showError(error);
            root.removeAllViews();
            LinearLayout wrap = column();
            wrap.setPadding(dp(20), dp(20), dp(20), dp(20));
            wrap.addView(waButton("Retry", true, this::fetchRooms));
            root.addView(wrap);
        });
    }

    private Set<String> archivedRooms() {
        return getPreferences(MODE_PRIVATE).getStringSet("archived:" + accountKey(), Set.of());
    }

    private void toggleArchiveRoom(String code, boolean archive) {
        Set<String> updated = new HashSet<>(archivedRooms());
        if (archive) updated.add(code);
        else updated.remove(code);
        getPreferences(MODE_PRIVATE).edit().putStringSet("archived:" + accountKey(), updated).apply();
        toast(archive ? "Room archived (double tap Archived tab to view)" : "Room unarchived");
        renderRoomsList();
    }

    private void renderRoomsList() {
        if (root == null || roomId != null || !roomsVisible) return;
        root.removeAllViews();
        Set<String> archived = archivedRooms();
        int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        int shown = 0;
        java.util.List<JSONObject> ordered=new java.util.ArrayList<>();
        for(int i=0;i<cachedRooms.length();i++)if(cachedRooms.optJSONObject(i)!=null)ordered.add(cachedRooms.optJSONObject(i));
        ordered.sort((left,right)->RoomRules.compare(
            RoomState.pinned(this,left.optString("id")),RoomState.activity(this,left.optString("id"),left.optLong("lastActivityAt",left.optLong("createdAt"))),left.optLong("createdAt"),left.optString("id"),
            RoomState.pinned(this,right.optString("id")),RoomState.activity(this,right.optString("id"),right.optLong("lastActivityAt",right.optLong("createdAt"))),right.optLong("createdAt"),right.optString("id")));
        for (JSONObject room : ordered) {
            if (room == null) continue;
            String code = room.optString("id");
            String name = room.optString("name", code);
            String creator = room.optString("creatorName", "Guest");
            boolean isArchived = archived.contains(code);
            boolean isYourRoom = room.optBoolean("isYourRoom");
            if (activeRoomTab == 0 && isArchived) continue;
            if (activeRoomTab == 1 && (isArchived || !isYourRoom)) continue;
            if (activeRoomTab == 2 && !isArchived) continue;
            if (!roomFilter.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(roomFilter)
                && !code.toLowerCase(Locale.ROOT).contains(roomFilter)
                && !creator.toLowerCase(Locale.ROOT).contains(roomFilter)) continue;

            boolean locked = room.optBoolean("hasPassword");
            int membersCount = room.optInt("memberCount");
            int onlineCount = room.optInt("onlineCount");
            long expiresAt = room.optLong("expiresAt");

            LinearLayout item = row();
            item.setPadding(dp(14), dp(13), dp(14), dp(13));
            item.setMinimumHeight(dp(86));
            item.setBackgroundColor(cHome());

            TextView avatar = new TextView(this);
            String initials = name.isEmpty() ? "H" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            avatar.setText(initials);
            avatar.setTextSize(19);
            avatar.setTypeface(Typeface.DEFAULT_BOLD);
            avatar.setTextColor(WHITE);
            avatar.setGravity(Gravity.CENTER);
            int avatarColor = AVATAR_COLORS[Math.abs(code.hashCode()) % AVATAR_COLORS.length];
            avatar.setBackground(shape(avatarColor, 26));
            LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(52), dp(52));
            avLp.rightMargin = dp(12);
            item.addView(avatar, avLp);

            LinearLayout mid = column();
            String titleLine = name + (locked ? "  🔒" : "") + (RoomState.muted(this,code) ? "  🔕" : "") + (RoomState.pinned(this,code) ? "  📌" : "");
            TextView nameView = label(titleLine, 17, cInk(), true);
            nameView.setSingleLine(false);
            mid.addView(nameView);

            String meta = (isYourRoom ? "Your room · " : "By " + creator + " · ")
                + onlineCount + "/" + membersCount + " online";
            TextView metaView = label(meta, 14, cHomeMuted());
            metaView.setPadding(0, dp(4), 0, 0);
            metaView.setSingleLine(false);
            mid.addView(metaView);
            String latestBody=RoomState.body(this,code);
            if(!latestBody.isEmpty()){
                TextView preview=label(RoomState.preview(this,code)?latestBody:"Message received",14,cHomeMuted());
                preview.setMaxLines(2);preview.setEllipsize(TextUtils.TruncateAt.END);mid.addView(preview);
            }
            item.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));

            LinearLayout right = column();
            right.setGravity(Gravity.END);
            right.setPadding(dp(12), 0, 0, 0);
            boolean joined = room.optBoolean("isJoined");
            int unread = joined ? RoomState.unread(this, code) : 0;
            int green = isDarkMode() ? 0xff42df89 : 0xff007c43;
            if (joined && RoomState.latest(this, code) > 0) {
                long stamp = RoomState.activity(this, code, room.optLong("lastActivityAt"));
                if (stamp > 0) {
                    TextView time = label(roomMessageTime(stamp), 12, unread > 0 ? green : cHomeMuted(), unread > 0);
                    right.addView(time);
                }
            }
            boolean expiring=expiresAt-System.currentTimeMillis()<3600000;
            TextView expiryView=label("Expires in "+formatExpiryShort(expiresAt),12,expiring?cDanger():cHomeMuted());
            expiryView.setContentDescription("Room expires in "+formatExpiryShort(expiresAt));
            right.addView(expiryView);
            TextView codePill = label(code, 11, cAccent(), true);
            codePill.setBackgroundColor(Color.TRANSPARENT);
            codePill.setPadding(0, dp(5), 0, 0);
            LinearLayout details = row();
            details.setGravity(Gravity.CENTER_VERTICAL);
            details.addView(codePill);
            if (unread > 0) {
                TextView badge = label(Unread.badge(unread), 12, 0xff042717, true);
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(shape(0xff42df89, 16));
                badge.setMinWidth(dp(22));
                badge.setMinHeight(dp(22));
                badge.setPadding(dp(5), 0, dp(5), 0);
                badge.setContentDescription(unread > 99 ? "Over 99 unread messages"
                    : unread + (unread == 1 ? " unread message" : " unread messages"));
                LinearLayout.LayoutParams badgeLayout = new LinearLayout.LayoutParams(-2, -2);
                badgeLayout.setMarginStart(dp(6));
                details.addView(badge, badgeLayout);
            }
            right.addView(details);
            item.addView(right);

            item.setOnClickListener(v -> {
                if (busy) return;
                if (locked && !isYourRoom && !room.optBoolean("isJoined")) showJoinDialog(code, true);
                else joinRoom(code, "", signedInAccount ? username : "", name);
            });
            item.setOnLongClickListener(v -> { showRoomActions(room); return true; });
            item.setOnTouchListener(new View.OnTouchListener() {
                float downX, downY;
                boolean swiping;
                @Override public boolean onTouch(View v, MotionEvent ev) {
                    switch (ev.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN -> { downX = ev.getRawX(); downY = ev.getRawY(); swiping = false; }
                        case MotionEvent.ACTION_MOVE -> {
                            float dx = ev.getRawX() - downX, dy = ev.getRawY() - downY;
                            if (!swiping && dx > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                                swiping = true;
                                v.getParent().requestDisallowInterceptTouchEvent(true);
                            }
                            if (swiping) {
                                v.setTranslationX(Math.max(0f, Math.min(dp(80), dx)));
                                return true;
                            }
                        }
                        case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (swiping) {
                                boolean trigger = v.getTranslationX() >= dp(48);
                                v.animate().translationX(0f).setDuration(140).start();
                                v.getParent().requestDisallowInterceptTouchEvent(false);
                                if (trigger && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                                    toggleArchiveRoom(code, !isArchived);
                                }
                                return true;
                            }
                        }
                    }
                    return false;
                }
            });
            root.addView(item);

            View divider = new View(this);
            divider.setBackgroundColor(cDivider());
            LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(-1, dp(1));
            divLp.leftMargin = dp(74);
            root.addView(divider, divLp);
            shown++;
        }

        if (shown == 0) {
            LinearLayout empty = column();
            empty.setPadding(dp(24), dp(48), dp(24), dp(24));
            empty.setGravity(Gravity.CENTER);
            empty.addView(label(roomFilter.isEmpty() ? "No active chat rooms yet" : "No rooms match \"" + roomFilter + "\"", 16, cMuted()));
            empty.addView(space(12));
            empty.addView(waButton("Create a room", true, this::showCreateRoomDialog));
            root.addView(empty);
        }
    }

    private void showRoomActions(JSONObject room) {
        String code=room.optString("id");
        boolean pinned=RoomState.pinned(this,code),muted=RoomState.muted(this,code),archived=archivedRooms().contains(code);
        String[] choices={pinned?"Unpin room":"Pin room",muted?"Unmute notifications":"Mute notifications",RoomState.mentions(this,code)?"Turn off mention alerts while muted":"Notify for mentions while muted",archived?"Unarchive room":"Archive room"};
        roomAwareDialog().setTitle(room.optString("name","Room")).setItems(choices,(dialog,which)->{
            switch(which){
                case 0 -> {RoomState.pin(this,code,!pinned);renderRoomsList();}
                case 1 -> {if(muted){RoomState.mute(this,code,0);renderRoomsList();}else showMuteRoom(code);}
                case 2 -> {RoomState.mentions(this,code,!RoomState.mentions(this,code));renderRoomsList();}
                case 3 -> toggleArchiveRoom(code,!archived);
            }
        }).setNegativeButton("Cancel",null).show();
    }

    private void showMuteRoom(String code) {
        String[] choices={"1 hour","8 hours","Until I unmute"};
        roomAwareDialog().setTitle("Mute notifications").setItems(choices,(dialog,which)->{
            long until=which==2?Long.MAX_VALUE:System.currentTimeMillis()+(which==0?3600000L:28800000L);
            RoomState.mute(this,code,until);renderRoomsList();
        }).setNegativeButton("Cancel",null).show();
    }

    private void showCreateRoomDialog() {
        LinearLayout form = column();
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText name = field("Room name (optional)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 48);
        EditText creatorField = field("Your name (optional)", InputType.TYPE_CLASS_TEXT, 24);
        if (signedInAccount) {
            creatorField.setText(username);
            creatorField.setEnabled(false);
        }
        EditText password = field("Member password (optional)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 64);
        EditText desc = field("Description (optional)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 180);

        form.addView(name);
        form.addView(creatorField);
        form.addView(password);
        NumberPicker[] expiry = addExpiryWheels(form, 1440);
        form.addView(desc);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = roomAwareDialog()
            .setTitle("New chat room")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Create", null)
            .create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int mins = expiryMinutes(expiry);
            if (mins < 1) {
                toast("Choose at least 1 minute.");
                return;
            }
            String pass = password.getText().toString();
            if (!pass.isEmpty() && pass.length() < 8) {
                toast("Password must be at least 8 characters.");
                return;
            }
            JSONObject body = json(
                "name", value(name),
                "creatorName", signedInAccount ? username : value(creatorField),
                "password", pass,
                "expiresMinutes", mins,
                "description", value(desc)
            );
            dialog.dismiss();
            run(() -> api.request("POST", "rooms", body), data -> {
                String generatedKey = data.optString("adminKey", "");
                roomAdminKey = generatedKey;
                enterRoom(data, true);
                if (!generatedKey.isEmpty()) {
                    roomAwareDialog()
                        .setTitle("Admin password")
                        .setMessage("Save this admin key to log in as ADMIN from any device:\n\n" + generatedKey)
                        .setPositiveButton("Copy", (d, w) -> copyText("Admin password", generatedKey))
                        .setNegativeButton("OK", null)
                        .show();
                }
            }, error -> {
                if (error instanceof HuskyApi.ApiException apiError && "guest_room_limit".equals(apiError.code)) {
                    roomAwareDialog()
                        .setTitle("Guest room limit")
                        .setMessage(apiError.getMessage())
                        .setPositiveButton("Sign up", (d, w) -> showRoomLimitAuth(true))
                        .setNeutralButton("Sign in", (d, w) -> showRoomLimitAuth(false))
                        .setNegativeButton("Close", null)
                        .show();
                } else {
                    showErrorToast(error);
                }
            });
        });
    }

    private void showRoomLimitAuth(boolean signup) {
        showAuth(signup, this::showRooms);
    }

    private NumberPicker[] addExpiryWheels(LinearLayout form, int initialMinutes) {
        TextView title = label("Room expiry", 16, cInk(), true);
        title.setPadding(0, dp(12), 0, 0);
        form.addView(title);
        LinearLayout wheels = row();
        form.addView(wheels);
        String[] units = {"Days", "Hours", "Minutes"};
        int[] limits = {30, 23, 59};
        NumberPicker[] pickers = new NumberPicker[3];
        for (int i = 0; i < pickers.length; i++) {
            LinearLayout column = column();
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            wheels.addView(column, new LinearLayout.LayoutParams(0, -2, 1));
            TextView unit = label(units[i], 14, cMuted());
            column.addView(unit);
            NumberPicker picker = new NumberPicker(this);
            picker.setMinValue(0);
            picker.setMaxValue(limits[i]);
            picker.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            picker.setContentDescription(units[i]);
            picker.setWrapSelectorWheel(true);
            column.addView(picker, new LinearLayout.LayoutParams(-2, dp(112)));
            pickers[i] = picker;
        }
        int minutes = Math.max(1, Math.min(43200, initialMinutes));
        pickers[0].setValue(minutes / 1440);
        pickers[1].setValue(minutes / 60 % 24);
        pickers[2].setValue(minutes % 60);
        Runnable updateLimits = () -> {
            boolean maxDays = pickers[0].getValue() == 30;
            for (int i = 1; i < pickers.length; i++) {
                if (maxDays) pickers[i].setValue(0);
                pickers[i].setMaxValue(maxDays ? 0 : limits[i]);
                pickers[i].setWrapSelectorWheel(!maxDays);
                pickers[i].setEnabled(!maxDays);
            }
        };
        pickers[0].setOnValueChangedListener((picker, previous, next) -> updateLimits.run());
        updateLimits.run();
        return pickers;
    }

    private int expiryMinutes(NumberPicker[] pickers) {
        return pickers[0].getValue() * 1440 + pickers[1].getValue() * 60 + pickers[2].getValue();
    }

    private void showJoinDialog(String existingCode, boolean locked) {
        LinearLayout form = column();
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText codeField = field("6-character Room Code", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS, 12);
        codeField.setText(existingCode);
        EditText nameField = field("Your display name (blank = auto)", InputType.TYPE_CLASS_TEXT, 24);
        if (signedInAccount) {
            nameField.setText(username);
            nameField.setEnabled(false);
        }
        EditText passField = field(locked ? "Room password or Admin key" : "Room / Admin password (if any)",
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 64);

        form.addView(codeField);
        form.addView(nameField);
        form.addView(passField);

        roomAwareDialog()
            .setTitle("Join room")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Join", (d, w) -> joinRoom(value(codeField), passField.getText().toString(),
                signedInAccount ? username : value(nameField)))
            .show();
    }

    private void joinRoom(String rawCode, String password, String displayName) {
        String title = "Room " + rawCode;
        for (int i = 0; i < cachedRooms.length(); i++) {
            JSONObject room = cachedRooms.optJSONObject(i);
            if (room != null && rawCode.equalsIgnoreCase(room.optString("id"))) {
                title = room.optString("name", title);
                break;
            }
        }
        joinRoom(rawCode, password, displayName, title);
    }

    private void joinRoom(String rawCode, String password, String displayName, String title) {
        if (busy || destroyed) return;
        String code = rawCode.toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9]{6}")) {
            toast("Enter a valid 6-character room code.");
            return;
        }
        long started = SystemClock.elapsedRealtime();
        boolean measureRoomOpen = roomTimingKey != null && started < roomTimingExpiresAt && roomTimingSamples < 5;
        boolean showLoading = roomId == null;
        if (showLoading) {
            openingRoom = true;
            roomsVisible = false;
            viewVersion++;
            hideKeyboard();
            buildRoomScreen(title, code, false);
        }
        boolean anonymous = !signedInAccount && displayName.isEmpty() && password.isEmpty();
        JSONObject body = json("password", password, "displayName", displayName, "anonymous", anonymous,
            "includeThread", true, "measureRoomOpen", measureRoomOpen);
        String headerKey = password.isEmpty() ? null : password;
        int version = viewVersion;
        joiningRoom = true;
        busy = true;
        requests.execute(() -> {
            try {
                JSONObject data = api.request("POST", "rooms/" + code + "/join", body, headerKey);
                long received = SystemClock.elapsedRealtime();
                main.post(() -> {
                    if (destroyed || version != viewVersion) return;
                    busy = false;
                    joiningRoom = false;
                    JSONObject mem = data.optJSONObject("member");
                    roomAdminKey = (mem != null && "admin".equals(mem.optString("role")) && headerKey != null)
                        ? headerKey : "";
                    enterRoom(data, false);
                    if ((BuildConfig.DEBUG || measureRoomOpen) && data.has("messages") && code.equals(roomId)) {
                        ScrollView openingThread = thread;
                        openingThread.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                            @Override public boolean onPreDraw() {
                                openingThread.getViewTreeObserver().removeOnPreDrawListener(this);
                                long firstDrawMs = SystemClock.elapsedRealtime() - started;
                                long joinMs = received - started;
                                if (BuildConfig.DEBUG) Log.d("HuskyRoom", "Join and history: " + joinMs
                                    + " ms, first draw: " + firstDrawMs + " ms");
                                if (measureRoomOpen && openingThread == thread && code.equals(roomId)) {
                                    int serverMs = data.optInt("roomOpeningServerMs", -1);
                                    main.post(() -> reportRoomOpenTiming(code, joinMs, firstDrawMs, serverMs));
                                }
                                return true;
                            }
                        });
                    }
                    openPendingNotificationRoom();
                });
            } catch (Exception error) {
                main.post(() -> {
                    if (destroyed || version != viewVersion) return;
                    busy = false;
                    joiningRoom = false;
                    openingRoom = false;
                    if (showLoading) showRooms();
                    showErrorToast(error);
                    openPendingNotificationRoom();
                });
            }
        });
    }

    // =========================================================================
    // WHATSAPP-STYLE CHAT ROOM SCREEN
    // =========================================================================
    private void enterRoom(JSONObject data, boolean justCreated) {
        clearMessageSelection();
        JSONObject room = data.optJSONObject("room");
        if (room == null || !room.optString("id").matches("[A-Z0-9]{6}")) {
            toast("The server did not return a valid room.");
            if (roomId == null) showRooms();
            return;
        }
        boolean reuseRoomScreen = openingRoom;
        openingRoom = false;
        roomsVisible = false;
        navigation.reset();
        roomId = room.optString("id");
        screenshotRoomId = accountKey().equals(developerCaptureProfile) ? roomId : null;
        developerCaptureProfile = null;
        getPreferences(MODE_PRIVATE).edit().putString("room_profile",accountKey()).apply();
        RoomState.reconcile(this,room);
        HuskyPush.visibleRoom = roomId;
        getPreferences(MODE_PRIVATE).edit().putString("push_account_key", accountKey()).apply();
        HuskyPush.activate(this, api, roomId);
        JSONObject mem = data.optJSONObject("member");
        if (mem != null) {
            myRole = mem.optString("role", "member");
            amCreator = mem.optBoolean("isCreator");
            myDisplayName = mem.optString("displayName", username);
        } else if (justCreated) {
            myRole = "admin";
            amCreator = true;
            myDisplayName = data.optString("creatorName", username);
        }
        rendered = "";
        roomSearch = null;
        dayLabels.clear();
        messageViews.clear();
        messageViewKeys.clear();
        pendingRoomKey = accountKey() + "|" + roomId;
        pendingViews.clear();
        supportsSendRetry = data.optBoolean("idempotentSend");
        sending = pendingMessages.getOrDefault(pendingRoomKey, List.of()).stream().anyMatch(message -> message.inFlight);
        notificationMessageIds.clear();
        notificationBaselineReady = false;
        currentThread = null;
        replyToId = 0;
        viewVersion++;
        hideKeyboard();

        String roomName = room.optString("name", roomId);
        if (reuseRoomScreen) {
            updateRoomTitle(roomName);
            setChatCaptureProtected(true);
        } else {
            buildRoomScreen(roomName, roomId, true);
        }

        applySharedText();
        if (data.optJSONArray("messages") != null && mem != null) {
            displayThread(data);
            main.removeCallbacks(refresh);
            main.postDelayed(refresh, HuskyPush.registered(this, roomId) ? 20000 : 4000);
        } else {
            scheduleRefresh();
        }
    }

    private void buildRoomScreen(String roomName, String code, boolean animateEntrance) {
        screenBack = null;
        LinearLayout page = column();
        page.setBackgroundColor(cBg());

        // Chat top bar. System Back also works while a room is loading.
        LinearLayout topBar = column();
        topBar.setBackgroundColor(cBar());
        LinearLayout chatHeader = row();
        topBar.addView(chatHeader);
        chatTopBar = topBar;
        regularChatHeader = chatHeader;

        roomAvatar = new TextView(this);
        roomAvatar.setTextSize(16);
        roomAvatar.setTypeface(Typeface.DEFAULT_BOLD);
        roomAvatar.setTextColor(WHITE);
        roomAvatar.setGravity(Gravity.CENTER);
        roomAvatar.setBackground(shape(AVATAR_COLORS[Math.abs(code.hashCode()) % AVATAR_COLORS.length], 19));
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(38), dp(38));
        avLp.rightMargin = dp(10);
        chatHeader.addView(roomAvatar, avLp);

        LinearLayout titleCol = column();
        roomTitle = label("", 17, WHITE, true);
        roomTitle.setSingleLine();
        roomTitle.setEllipsize(TextUtils.TruncateAt.END);
        updateRoomTitle(roomName);
        roomSubtitle = label("Loading messages…", 14, cHeaderSub());
        roomSubtitle.setSingleLine(false);
        roomSubtitle.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        titleCol.addView(roomTitle);
        titleCol.addView(roomSubtitle);
        titleCol.setOnClickListener(v -> showRoomInfoDialog());
        chatHeader.addView(titleCol, new LinearLayout.LayoutParams(0, -2, 1));

        topUsernameBtn = label(myDisplayName, 13, cAccent(), true);
        Drawable resetIcon = getDrawable(R.drawable.ic_regenerate_name).mutate();
        resetIcon.setTint(cAccent());
        topUsernameBtn.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, resetIcon, null);
        topUsernameBtn.setCompoundDrawablePadding(dp(4));
        topUsernameBtn.setBackground(shape(cCard(), 12));
        topUsernameBtn.setPadding(dp(9), dp(5), dp(9), dp(5));
        topUsernameBtn.setSingleLine(true);
        topUsernameBtn.setMaxWidth(dp(135));
        topUsernameBtn.setEllipsize(TextUtils.TruncateAt.END);
        topUsernameBtn.setGravity(Gravity.CENTER_VERTICAL);
        updateUsernameButton();
        topUsernameBtn.setOnClickListener(v -> regenerateUsername());
        LinearLayout.LayoutParams unLp = new LinearLayout.LayoutParams(-2, -2);
        unLp.gravity = Gravity.CENTER_VERTICAL;
        unLp.leftMargin = dp(6);
        unLp.rightMargin = dp(4);
        chatHeader.addView(topUsernameBtn, unLp);

        settingsActionBtn = iconAction(R.drawable.ic_room_settings, "Room settings", this::showRoomSettingsScreen);
        settingsActionBtn.setVisibility("admin".equals(myRole) ? View.VISIBLE : View.GONE);
        chatHeader.addView(settingsActionBtn);
        TextView roomOverflow = overflowAction(anchor -> {
            PopupMenu menu = new PopupMenu(this, anchor);
            menu.getMenu().add(0, 8, 0, "Search messages");
            menu.getMenu().add(0, 1, 0, "Edit my username");
            menu.getMenu().add(0, 2, 1, "People here");
            menu.getMenu().add(0, 3, 2, "Room info & rules");
            menu.getMenu().add(0, 4, 3, "Share invite");
            menu.getMenu().add(0, 5, 4, "Open in browser");
            if ("admin".equals(myRole)) menu.getMenu().add(0, 6, 5, "Room settings");
            menu.getMenu().add(0, 9, 6, "Tutorial");
            menu.getMenu().add(0, 7, 7, "Leave room");
            menu.setOnMenuItemClickListener(item -> {
                switch (item.getItemId()) {
                    case 1 -> showRenameDialog();
                    case 2 -> showPeopleMenu(anchor);
                    case 3 -> showRoomInfoDialog();
                    case 4 -> shareInvite();
                    case 5 -> openInBrowser(api.host() + "/?room=" + roomId);
                    case 6 -> showRoomSettingsScreen();
                    case 7 -> { busy = false; leaveRoom(true); }
                    case 8 -> showMessageSearch(topBar, chatHeader);
                    case 9 -> showTutorial();
                }
                return true;
            });
            menu.show();
        });
        chatHeader.addView(roomOverflow);
        page.addView(topBar);

        roomLoadingBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        roomLoadingBar.setIndeterminate(true);
        roomLoadingBar.setIndeterminateTintList(ColorStateList.valueOf(WA_FAB));
        roomLoadingBar.setPadding(0, 0, 0, 0);
        roomLoadingBar.setMinimumHeight(0);
        roomLoadingBar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        page.addView(roomLoadingBar, new LinearLayout.LayoutParams(-1, dp(2)));

        status = label("", 13, cDanger());
        status.setPadding(dp(12), dp(2), dp(12), dp(2));
        status.setVisibility(View.GONE);
        page.addView(status);

        olderMessagesBefore = 0;
        olderMessagesButton = waButton("Older messages", false, () -> showOlderMessages(olderMessagesBefore));
        olderMessagesButton.setVisibility(View.GONE);
        page.addView(olderMessagesButton);

        thread = new ScrollView(this);
        thread.setFillViewport(true);
        thread.setOnScrollChangeListener((v, x, y, oldX, oldY) -> positionReactionPicker());
        messages = column();
        messages.setPadding(dp(10), dp(10), dp(10), dp(10));
        messages.setGravity(Gravity.BOTTOM);
        messages.setClipChildren(false);
        thread.addView(messages);
        page.addView(thread, new LinearLayout.LayoutParams(-1, 0, 1));

        mutedBanner = label("You are muted by an admin. You can still read messages.", 13, cDanger());
        mutedBanner.setBackgroundColor(cDangerSurface());
        mutedBanner.setPadding(dp(14), dp(8), dp(14), dp(8));
        mutedBanner.setVisibility(View.GONE);
        page.addView(mutedBanner);

        replyBanner = row();
        replyBanner.setBackgroundColor(cCard());
        replyBanner.setPadding(dp(12), dp(6), dp(8), dp(6));
        replyBanner.setVisibility(View.GONE);
        View replyAccent = new View(this);
        replyAccent.setBackgroundColor(WA_TEAL);
        LinearLayout.LayoutParams accLp = new LinearLayout.LayoutParams(dp(4), dp(28));
        accLp.rightMargin = dp(8);
        replyBanner.addView(replyAccent, accLp);
        replyBannerText = label("", 13, cInk());
        replyBannerText.setSingleLine();
        replyBannerText.setEllipsize(TextUtils.TruncateAt.END);
        replyBanner.addView(replyBannerText, new LinearLayout.LayoutParams(0, -2, 1));
        TextView cancelReply = label("✕", 16, cMuted(), true);
        cancelReply.setPadding(dp(10), dp(4), dp(10), dp(4));
        cancelReply.setOnClickListener(v -> clearReply());
        replyBanner.addView(cancelReply);
        page.addView(replyBanner);

        mentionChoices = column();
        mentionPicker = new ScrollView(this);
        mentionPicker.setBackground(shape(cCard(), 12));
        mentionPicker.addView(mentionChoices);
        mentionPicker.setVisibility(View.GONE);
        visibleMentions = List.of();
        completedMentionCursor = -1;
        LinearLayout.LayoutParams mentionLayout = new LinearLayout.LayoutParams(-1, dp(168));
        mentionLayout.setMargins(dp(8), 0, dp(8), 0);
        page.addView(mentionPicker, mentionLayout);

        // Bottom composer bar.
        LinearLayout composerBar = row();
        composerBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        composerBar.setBackgroundColor(cBg());

        LinearLayout pill = row();
        pill.setBackground(shape(cCard(), 24));
        pill.setPadding(dp(8), dp(2), dp(8), dp(2));

        TextView emojiBtn = new TextView(this);
        emojiBtn.setText("☺");
        emojiBtn.setTextSize(21);
        emojiBtn.setTextColor(cMuted());
        emojiBtn.setPadding(dp(6), dp(6), dp(4), dp(6));
        emojiBtn.setOnClickListener(v -> togglePicker("emoji"));
        pill.addView(emojiBtn);

        TextView gifBtn = label("GIF", 12, cAccent(), true);
        gifBtn.setBackground(shape(cCard(), 8));
        gifBtn.setPadding(dp(7), dp(4), dp(7), dp(4));
        gifBtn.setOnClickListener(v -> togglePicker("gif"));
        pill.addView(gifBtn);

        composer = new EditText(this) {
            @Override protected void onSelectionChanged(int start, int end) {
                super.onSelectionChanged(start, end);
                if (this == composer) {
                    if (end != completedMentionCursor) completedMentionCursor = -1;
                    scheduleMentionSuggestions();
                }
            }
        };
        composer.setHint("Message");
        ChatText.selection(this, composer);
        composer.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        composer.setMaxLines(4);
        composer.setFilters(new InputFilter[] {new InputFilter.LengthFilter(255)});
        composer.setTextColor(cInk());
        composer.setHintTextColor(cMuted());
        composer.setTextSize(16);
        composer.setBackground(null);
        composer.setPadding(dp(8), dp(10), dp(6), dp(10));
        composer.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && pickerDrawer != null) pickerDrawer.setVisibility(View.GONE);
            scheduleMentionSuggestions();
        });
        composer.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                completedMentionCursor = -1;
                scheduleMentionSuggestions();
            }
        });
        pill.addView(composer, new LinearLayout.LayoutParams(0, -2, 1));
        composerBar.addView(pill, new LinearLayout.LayoutParams(0, -2, 1));

        sendButton = new Button(this);
        sendButton.setText("➤");
        sendButton.setTextSize(18);
        sendButton.setTextColor(WA_TEAL_DARK);
        sendButton.setBackground(shape(WA_FAB, 24));
        sendButton.setOnClickListener(v -> send());
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(dp(46), dp(46));
        sendLp.leftMargin = dp(6);
        composerBar.addView(sendButton, sendLp);
        page.addView(composerBar);

        // WhatsApp-style Bottom Emoji / GIF / Sticker Drawer
        pickerDrawer = buildPickerDrawer();
        pickerDrawer.setVisibility(View.GONE);
        page.addView(pickerDrawer, new LinearLayout.LayoutParams(-1, dp(250)));

        applyEdgeToEdgeInsets(page, topBar, 14, 8, 14, 8);
        setChatCaptureProtected(true);
        chatFrame = new FrameLayout(this);
        chatFrame.addView(page, new FrameLayout.LayoutParams(-1, -1));
        roomLoadingControls = new View[] {titleCol, roomOverflow, emojiBtn, gifBtn};
        for (View control : roomLoadingControls) control.setEnabled(false);
        topUsernameBtn.setVisibility(View.GONE);
        settingsActionBtn.setVisibility(View.GONE);
        composer.setEnabled(false);
        sendButton.setEnabled(false);
        sendButton.setAlpha(0.55f);
        setBaseScreen(chatFrame);
        if (animateEntrance) {
            page.setAlpha(0f);
            page.setTranslationX(dp(24));
            page.animate().alpha(1f).translationX(0f).setDuration(170).start();
        }
        page.requestApplyInsets();
    }

    private void scheduleMentionSuggestions() {
        composer.removeCallbacks(updateMentions);
        composer.post(updateMentions);
    }

    private void showMentionSuggestions() {
        if (roomId == null || currentThread == null || !composer.isEnabled() || !composer.hasFocus()) {
            mentionPicker.setVisibility(View.GONE);
            return;
        }
        Editable text = composer.getText();
        int cursor = composer.getSelectionEnd();
        int start = RoomRules.mentionStart(text, cursor);
        if (start < 0 || cursor == completedMentionCursor || composer.getSelectionStart() != cursor) {
            mentionPicker.setVisibility(View.GONE);
            return;
        }
        String prefix = text.subSequence(start + 1, cursor).toString().toLowerCase(Locale.ROOT);
        JSONArray members = currentThread.optJSONArray("members");
        Set<String> seen = new HashSet<>();
        seen.add("all");
        Set<String> blocked = blockedSenders();
        List<String> names = new ArrayList<>();
        if ("all".startsWith(prefix)) names.add("all");
        for (int i = 0; members != null && i < members.length(); i++) {
            JSONObject member = members.optJSONObject(i);
            if (member == null || blocked.contains(member.optString("visitorId"))) continue;
            String name = member.optString("displayName"), normalized = name.toLowerCase(Locale.ROOT);
            if (!name.isEmpty() && !name.equalsIgnoreCase(myDisplayName) && normalized.startsWith(prefix)
                && seen.add(normalized)) names.add(name);
        }
        if (names.isEmpty()) {
            mentionPicker.setVisibility(View.GONE);
            return;
        }
        if (!names.equals(visibleMentions)) {
            visibleMentions = names;
            mentionChoices.removeAllViews();
            for (String name : names) {
                addMentionChoice(name, "all".equals(name) ? "Mention everyone in this room" : null);
            }
            ViewGroup.LayoutParams size = mentionPicker.getLayoutParams();
            size.height = Math.min(dp(168), names.size() * dp(46));
            mentionPicker.setLayoutParams(size);
            mentionPicker.scrollTo(0, 0);
        }
        mentionPicker.setVisibility(View.VISIBLE);
    }

    private void addMentionChoice(String name, String detail) {
        LinearLayout option = column();
        option.setGravity(Gravity.CENTER_VERTICAL);
        option.setPadding(dp(14), 0, dp(14), 0);
        option.addView(label("@" + name, 15, cInk(), true));
        if (detail != null) option.addView(label(detail, 12, cMuted()));
        option.setContentDescription(detail == null ? "Mention " + name : detail);
        option.setOnClickListener(view -> insertMention(name));
        mentionChoices.addView(option, new LinearLayout.LayoutParams(-1, dp(46)));
    }

    private void insertMention(String name) {
        Editable text = composer.getText();
        int cursor = composer.getSelectionEnd();
        int start = RoomRules.mentionStart(text, cursor);
        if (start < 0) return;
        int end = cursor;
        while (end < text.length()) {
            int next = Character.codePointAt(text, end);
            if (!Character.isLetterOrDigit(next) && next != '_') break;
            end += Character.charCount(next);
        }
        String mention = "@" + name;
        boolean hasSpace = end < text.length() && Character.isWhitespace(text.charAt(end));
        if (!hasSpace) mention += " ";
        if (text.length() - (end - start) + mention.length() > 255) {
            toast("This mention would exceed the message limit.");
            return;
        }
        text.replace(start, end, mention);
        int position = start + mention.length() + (hasSpace ? 1 : 0);
        composer.setSelection(position);
        completedMentionCursor = position;
        mentionPicker.setVisibility(View.GONE);
    }

    private void updateRoomTitle(String name) {
        roomTitle.setText(name);
        roomAvatar.setText(name.isEmpty() ? "H" : name.substring(0, 1).toUpperCase(Locale.ROOT));
    }

    private LinearLayout buildPickerDrawer() {
        LinearLayout drawer = column();
        drawer.setBackgroundColor(cCard());

        LinearLayout tabs = row();
        tabs.setBackgroundColor(cCard());
        tabs.setPadding(dp(8), dp(6), dp(8), dp(6));

        TextView tabEmoji = label("Emoji", 13, cAccent(), true);
        tabEmoji.setPadding(dp(12), dp(6), dp(12), dp(6));
        tabEmoji.setOnClickListener(v -> switchPickerMode("emoji"));

        TextView tabGif = label("GIFs", 13, cAccent(), true);
        tabGif.setPadding(dp(12), dp(6), dp(12), dp(6));
        tabGif.setOnClickListener(v -> switchPickerMode("gif"));

        TextView tabSticker = label("Stickers", 13, cAccent(), true);
        tabSticker.setPadding(dp(12), dp(6), dp(12), dp(6));
        tabSticker.setOnClickListener(v -> switchPickerMode("sticker"));

        tabs.addView(tabEmoji);
        tabs.addView(tabGif);
        tabs.addView(tabSticker);
        tabs.addView(new View(this), new LinearLayout.LayoutParams(0, dp(1), 1));

        TextView closeBtn = label("✕", 16, cMuted(), true);
        closeBtn.setPadding(dp(12), dp(4), dp(12), dp(4));
        closeBtn.setOnClickListener(v -> drawer.setVisibility(View.GONE));
        tabs.addView(closeBtn);
        drawer.addView(tabs);

        mediaSearchRow = row();
        mediaSearchRow.setPadding(dp(10), dp(4), dp(10), dp(4));
        mediaSearchRow.setVisibility(View.GONE);
        mediaSearchInput = field("Search GIPHY…", InputType.TYPE_CLASS_TEXT, 50);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, -2, 1);
        sLp.rightMargin = dp(8);
        mediaSearchRow.addView(mediaSearchInput, sLp);
        Button goBtn = waButton("Search", true, () -> loadGiphyMedia(activePickerMode, value(mediaSearchInput)));
        mediaSearchRow.addView(goBtn);
        drawer.addView(mediaSearchRow);

        ScrollView pickerScroll = new ScrollView(this);
        pickerBody = column();
        pickerBody.setBackgroundColor(cCard());
        pickerBody.setPadding(dp(8), dp(6), dp(8), dp(8));
        pickerScroll.addView(pickerBody);
        drawer.addView(pickerScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        return drawer;
    }

    private void togglePicker(String mode) {
        if (pickerDrawer == null) return;
        hideKeyboard();
        if (pickerDrawer.getVisibility() == View.VISIBLE && mode.equals(activePickerMode)) {
            pickerDrawer.setVisibility(View.GONE);
            return;
        }
        pickerDrawer.setVisibility(View.VISIBLE);
        switchPickerMode(mode);
    }

    private void switchPickerMode(String mode) {
        activePickerMode = mode;
        if ("emoji".equals(mode)) {
            mediaSearchRow.setVisibility(View.GONE);
            renderEmojiGrid();
        } else {
            mediaSearchRow.setVisibility(View.VISIBLE);
            mediaSearchInput.setHint("sticker".equals(mode) ? "Search stickers…" : "Search GIFs…");
            loadGiphyMedia(mode, value(mediaSearchInput));
        }
    }

    private void renderEmojiGrid() {
        pickerBody.removeAllViews();
        // Category bar
        LinearLayout catRow = row();
        catRow.setPadding(0, 0, 0, dp(6));
        for (int i = 0; i < EMOJI_CATS.length; i++) {
            final int idx = i;
            TextView chip = label(EMOJI_CATS[i][0], 12, i == activeEmojiCat ? WHITE : cAccent(), true);
            chip.setBackground(shape(i == activeEmojiCat ? PRIMARY_BUTTON : cCard(), 10));
            chip.setPadding(dp(8), dp(4), dp(8), dp(4));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = dp(5);
            chip.setOnClickListener(v -> { activeEmojiCat = idx; renderEmojiGrid(); });
            catRow.addView(chip, lp);
        }
        android.widget.HorizontalScrollView hScroll = new android.widget.HorizontalScrollView(this);
        hScroll.setHorizontalScrollBarEnabled(false);
        hScroll.addView(catRow);
        pickerBody.addView(hScroll);

        // Parse grapheme clusters safely (supports surrogate pairs & variation selectors / ZWJ)
        String raw = EMOJI_CATS[activeEmojiCat][1];
        java.text.BreakIterator it = java.text.BreakIterator.getCharacterInstance();
        it.setText(raw);
        java.util.List<String> list = new java.util.ArrayList<>();
        int start = it.first();
        for (int end = it.next(); end != java.text.BreakIterator.DONE; start = end, end = it.next()) {
            list.add(raw.substring(start, end));
        }

        int cols = 7;
        LinearLayout currentRow = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % cols == 0) {
                currentRow = row();
                pickerBody.addView(currentRow);
            }
            final String emoji = list.get(i);
            TextView cell = new TextView(this);
            cell.setText(emoji);
            cell.setTextSize(24);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, dp(6), 0, dp(6));
            cell.setOnClickListener(v -> { if (composer != null) composer.append(emoji); });
            currentRow.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private void loadGiphyMedia(String mode, String query) {
        pickerBody.removeAllViews();
        pickerBody.addView(label("Loading " + ("sticker".equals(mode) ? "stickers…" : "GIFs…"), 14, cMuted()));
        requests.execute(() -> {
            HttpsURLConnection conn = null;
            try {
                if (cachedGiphyKey.isEmpty()) {
                    JSONObject media = api.request("GET", "media", null);
                    cachedGiphyKey = media.optString("apiKey", "");
                }
                if (cachedGiphyKey.isEmpty()) throw new Exception("GIPHY is not configured on the server.");
                String type = "sticker".equals(mode) ? "stickers" : "gifs";
                String endpoint = query.isEmpty() ? "trending" : "search";
                String url = "https://api.giphy.com/v1/" + type + "/" + endpoint
                    + "?api_key=" + URLEncoder.encode(cachedGiphyKey, "UTF-8")
                    + "&limit=18&rating=pg-13"
                    + (query.isEmpty() ? "" : "&q=" + URLEncoder.encode(query, "UTF-8"));
                conn = (HttpsURLConnection) URI.create(url).toURL().openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                if (conn.getResponseCode() != 200) throw new Exception("GIPHY request failed.");
                var out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                try (InputStream in = conn.getInputStream()) {
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                JSONObject payload = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
                JSONArray items = payload.optJSONArray("data");
                main.post(() -> {
                    if (!destroyed && roomId != null && mode.equals(activePickerMode)) renderGiphyGrid(items);
                });
            } catch (Exception err) {
                main.post(() -> {
                    if (destroyed || pickerBody == null) return;
                    pickerBody.removeAllViews();
                    pickerBody.addView(label(err.getMessage(), 14, cDanger()));
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private void renderGiphyGrid(JSONArray items) {
        pickerBody.removeAllViews();
        if (items == null || items.length() == 0) {
            pickerBody.addView(label("No results found.", 14, cMuted()));
            return;
        }
        int cols = 3;
        LinearLayout gridRow = null;
        int added = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject obj = items.optJSONObject(i);
            if (obj == null) continue;
            JSONObject images = obj.optJSONObject("images");
            if (images == null) continue;
            String preview = images.optJSONObject("fixed_width_small") != null
                ? images.optJSONObject("fixed_width_small").optString("url") : "";
            String full = images.optJSONObject("fixed_height") != null
                ? images.optJSONObject("fixed_height").optString("url") : preview;
            if (preview.isEmpty() || full.isEmpty()) continue;

            if (added % cols == 0) {
                gridRow = row();
                pickerBody.addView(gridRow);
            }
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackgroundColor(cEvent());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(96), 1);
            lp.setMargins(dp(3), dp(3), dp(3), dp(3));
            iv.setOnClickListener(v -> sendMedia(full));
            gridRow.addView(iv, lp);
            MediaLoader.load(iv, preview);
            added++;
        }
    }

    private void sendMedia(String gifUrl) {
        if (roomId == null || sending || !composer.isEnabled()) return;
        if (pickerDrawer != null) pickerDrawer.setVisibility(View.GONE);
        appendPendingSend(new PendingMessage("gif", "", gifUrl, 0));
    }

    private void scheduleRefresh() {
        main.removeCallbacks(refresh);
        if (visible && roomId != null) main.post(refresh);
    }

    private void refreshChat() {
        if (refreshing || roomId == null || !appUnlocked) return;
        refreshing = true;
        String code = roomId;
        String key = roomAdminKey;
        int version = viewVersion;
        long mutation = messageMutationVersion;
        requests.execute(() -> {
            try {
                JSONObject data = api.request("GET", "rooms/" + code, null, key);
                main.post(() -> {
                    refreshing = false;
                    if (!destroyed && viewVersion == version && roomId != null) {
                        if (mutation != messageMutationVersion) refreshChat();
                        else displayThread(data);
                    }
                });
            } catch (Exception error) {
                main.post(() -> {
                    refreshing = false;
                    if (destroyed || viewVersion != version || roomId == null) return;
                    if (error instanceof HuskyApi.ApiException apiError && (apiError.status == 404 || apiError.status == 403)) {
                        toast(error.getMessage());
                        showRooms();
                    } else if (roomLoadingBar.getVisibility() == View.VISIBLE) {
                        showError(error);
                    }
                });
            }
        });
    }

    private void showMessageSearch(LinearLayout topBar, View chatHeader) {
        roomSearch = new RoomSearch(topBar, chatHeader);
        roomSearch.open();
    }

    private record SearchableMessage(long id, String sender, TextView senderView, TextView bodyView) {}

    private static final class SearchHighlight extends CharacterStyle {
        private final boolean selected;

        SearchHighlight(boolean selected) {
            this.selected = selected;
        }

        @Override public void updateDrawState(TextPaint paint) {
            paint.bgColor = selected ? 0xffffad52 : 0xffffdb80;
            paint.setColor(0xff242017);
        }
    }

    private final class RoomSearch {
        private final LinearLayout topBar;
        private final View chatHeader;
        private final LinearLayout bar = column();
        private final EditText query = field("Search messages", InputType.TYPE_CLASS_TEXT, 255);
        private final TextView resultCount = label("", 12, cHeaderSub());
        private final TextView previous = action("↑", "Previous match", () -> move(-1));
        private final TextView next = action("↓", "Next match", () -> move(1));
        private final List<View> matches = new ArrayList<>();
        private Pattern pattern;
        private int selected = -1;

        RoomSearch(LinearLayout topBar, View chatHeader) {
            this.topBar = topBar;
            this.chatHeader = chatHeader;

            LinearLayout controls = row();
            controls.addView(action("✕", "Close search", this::close));
            query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            controls.addView(query, new LinearLayout.LayoutParams(0, -2, 1));
            controls.addView(previous);
            controls.addView(next);
            bar.addView(controls);
            resultCount.setPadding(dp(48), 0, 0, dp(2));
            resultCount.setVisibility(View.GONE);
            resultCount.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            bar.addView(resultCount);

            query.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    String term = s.toString().trim();
                    pattern = term.isEmpty() ? null
                        : Pattern.compile(Pattern.quote(term), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                    refresh(true);
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            query.setOnEditorActionListener((view, actionId, event) -> {
                if (actionId != EditorInfo.IME_ACTION_SEARCH) return false;
                hideKeyboard();
                jumpToSelection();
                return true;
            });
        }

        private TextView action(String icon, String description, Runnable onClick) {
            TextView button = label(icon, 22, WHITE, true);
            button.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            button.setGravity(Gravity.CENTER);
            button.setContentDescription(description);
            button.setOnClickListener(view -> onClick.run());
            return button;
        }

        void open() {
            if (pickerDrawer != null) pickerDrawer.setVisibility(View.GONE);
            chatHeader.setVisibility(View.GONE);
            topBar.addView(bar);
            updateControls();
            query.requestFocus();
            query.post(() -> {
                if (roomSearch == this && appUnlocked && query.hasFocus()) {
                    getSystemService(InputMethodManager.class).showSoftInput(query, InputMethodManager.SHOW_IMPLICIT);
                }
            });
        }

        void close() {
            if (query.hasFocus()) hideKeyboard();
            pattern = null;
            refresh(false);
            topBar.removeView(bar);
            chatHeader.setVisibility(View.VISIBLE);
            roomSearch = null;
        }

        void refresh(boolean jump) {
            long selectedId = !jump && selected >= 0 ? message(matches.get(selected)).id() : 0;
            matches.clear();
            selected = -1;
            for (int index = 0; index < messages.getChildCount(); index++) {
                View bubble = messages.getChildAt(index);
                if (!(bubble.getTag() instanceof SearchableMessage entry)) continue;
                highlight(entry.senderView(), false);
                highlight(entry.bodyView(), false);
                if (pattern == null || !(pattern.matcher(entry.sender()).find()
                    || entry.bodyView() != null && pattern.matcher(entry.bodyView().getText()).find())) continue;
                if (entry.id() == selectedId) selected = matches.size();
                matches.add(bubble);
            }
            if (selected < 0) selected = matches.size() - 1;
            highlightSelection(true);
            updateControls();
            if (jump || selectedId == 0) jumpToSelection();
        }

        private SearchableMessage message(View bubble) {
            return (SearchableMessage) bubble.getTag();
        }

        private void highlightSelection(boolean active) {
            if (selected < 0) return;
            SearchableMessage entry = message(matches.get(selected));
            highlight(entry.senderView(), active);
            highlight(entry.bodyView(), active);
        }

        private void highlight(TextView view, boolean active) {
            if (view == null) return;
            CharSequence text = view.getText();
            Matcher matcher = pattern == null ? null : pattern.matcher(text);
            boolean found = matcher != null && matcher.find();
            SearchHighlight[] oldSpans = text instanceof Spanned spans
                ? spans.getSpans(0, text.length(), SearchHighlight.class) : null;
            if (!found && (oldSpans == null || oldSpans.length == 0)) return;
            SpannableString updated = new SpannableString(text);
            if (oldSpans != null) {
                for (SearchHighlight span : oldSpans) updated.removeSpan(span);
            }
            if (found) {
                do {
                    updated.setSpan(new SearchHighlight(active), matcher.start(), matcher.end(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                } while (matcher.find());
            }
            view.setText(updated, TextView.BufferType.SPANNABLE);
        }

        private void move(int offset) {
            int target = selected + offset;
            if (selected < 0 || target < 0 || target >= matches.size()) return;
            highlightSelection(false);
            selected = target;
            highlightSelection(true);
            updateControls();
            jumpToSelection();
        }

        private void updateControls() {
            previous.setEnabled(selected > 0);
            next.setEnabled(selected >= 0 && selected + 1 < matches.size());
            previous.setAlpha(previous.isEnabled() ? 1f : 0.45f);
            next.setAlpha(next.isEnabled() ? 1f : 0.45f);
            resultCount.setVisibility(pattern == null ? View.GONE : View.VISIBLE);
            resultCount.setText(selected < 0 ? "No matches in loaded messages"
                : (selected + 1) + " / " + matches.size());
        }

        private void jumpToSelection() {
            if (selected < 0) return;
            View bubble = matches.get(selected);
            ScrollView scroller = thread;
            scroller.post(() -> {
                if (roomSearch == this && appUnlocked && selected >= 0
                    && matches.get(selected) == bubble && bubble.getParent() == messages) {
                    scroller.smoothScrollTo(0, Math.max(0, bubble.getTop() - dp(12)));
                }
            });
        }
    }

    private void showOlderMessages(long before) {
        if (before <= 0 || roomId == null) return;
        String id = roomId;
        String key = roomAdminKey;
        runSilent(() -> api.request("GET", "rooms/" + id + "?before=" + before, null, key), data -> {
            JSONArray entries = data.optJSONArray("messages");
            Set<String> blocked = blockedSenders();
            StringBuilder history = new StringBuilder();
            DateFormat time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
            for (int i = 0; entries != null && i < entries.length(); i++) {
                JSONObject message = entries.optJSONObject(i);
                if (message == null || blocked.contains(message.optString("senderId"))) continue;
                if (history.length() > 0) history.append("\n\n");
                if (!"event".equals(message.optString("kind"))) {
                    history.append(message.optString("displayName")).append(" · ")
                        .append(time.format(new Date(message.optLong("createdAt")))).append('\n');
                }
                history.append(message.optString("text"));
                if ("gif".equals(message.optString("kind"))) {
                    history.append("\n").append(message.optString("gifUrl"));
                }
            }
            TextView text = label(history.length() == 0 ? "No older messages." : history.toString(), 15, cInk());
            text.setPadding(dp(18), dp(10), dp(18), dp(14));
            text.setLinkTextColor(cLink());
            Linkify.addLinks(text, Linkify.WEB_URLS);
            text.setMovementMethod(LinkMovementMethod.getInstance());
            ScrollView scroll = new ScrollView(this);
            scroll.addView(text);
            AlertDialog.Builder dialog = roomAwareDialog()
                .setTitle("Older messages").setView(scroll).setNegativeButton("Close", null);
            long next = data.optLong("olderBefore", 0);
            if (next > 0) dialog.setPositiveButton("Load earlier", (d, w) -> showOlderMessages(next));
            dialog.show();
        }, this::showErrorToast);
    }

    private void displayThread(JSONObject data) {
        JSONObject room = data.optJSONObject("room");
        JSONObject mem = data.optJSONObject("member");
        if (room == null || mem == null) {
            showRooms();
            return;
        }
        boolean firstThread = currentThread == null;
        currentThread = data;
        if (roomLoadingBar.getVisibility() == View.VISIBLE) {
            roomLoadingBar.setVisibility(View.GONE);
            status.setVisibility(View.GONE);
            for (View control : roomLoadingControls) control.setEnabled(true);
            topUsernameBtn.setVisibility(View.VISIBLE);
            sendButton.setAlpha(1f);
            roomSubtitle.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_NONE);
        }
        supportsSendRetry = data.optBoolean("idempotentSend", supportsSendRetry);
        olderMessagesBefore = data.optLong("olderBefore", 0);
        olderMessagesButton.setVisibility(olderMessagesBefore > 0 ? View.VISIBLE : View.GONE);
        myRole = mem.optString("role", "member");
        amCreator = mem.optBoolean("isCreator");
        myDisplayName = mem.optString("displayName", myDisplayName);
        if (settingsActionBtn != null) {
            settingsActionBtn.setVisibility("admin".equals(myRole) ? View.VISIBLE : View.GONE);
        }
        updateUsernameButton();

        JSONArray membersArr = data.optJSONArray("members");
        int totalMembers = membersArr == null ? 0 : membersArr.length();
        boolean amMuted = false;
        long nowMs = System.currentTimeMillis();
        int onlineCount = 0;
        if (membersArr != null) {
            for (int i = 0; i < membersArr.length(); i++) {
                JSONObject m = membersArr.optJSONObject(i);
                if (m == null) continue;
                if (nowMs - m.optLong("lastSeen") < 30000) onlineCount++;
                if (myDisplayName.equals(m.optString("displayName")) && m.optBoolean("muted")) amMuted = true;
            }
        }
        mutedBanner.setVisibility(amMuted ? View.VISIBLE : View.GONE);
        composer.setEnabled(!amMuted);
        sendButton.setEnabled(!amMuted && !sending);
        if (composer.hasFocus()) scheduleMentionSuggestions();

        long expiresAt = room.optLong("expiresAt");
        String exp = expiresAt > 0 ? formatExpiryShort(expiresAt) : "";
        roomSubtitle.setText(onlineCount + "/" + totalMembers + " online"
            + ("admin".equals(myRole) ? " · ADMIN" : "") + (exp.isEmpty() ? "" : " · " + exp));

        JSONArray entries = data.optJSONArray("messages");
        if(visible&&roomId.equals(HuskyPush.visibleRoom)&&entries!=null){
            long latestId=0;
            for(int i=0;i<entries.length();i++){JSONObject entry=entries.optJSONObject(i);if(entry!=null&&!"event".equals(entry.optString("kind")))latestId=Math.max(latestId,entry.optLong("id"));}
            RoomState.opened(this,roomId,latestId);
        }
        String snapshot = entries == null ? "[]" : entries.toString();
        if (snapshot.equals(rendered)) return;
        rendered = snapshot;
        if (entries != null) {
            boolean incoming = false;
            for (int i = 0; i < entries.length(); i++) {
                JSONObject message = entries.optJSONObject(i);
                if (message == null || "event".equals(message.optString("kind"))) continue;
                long id = message.optLong("id");
                if (id <= 0 || !notificationMessageIds.add(id)) continue;
                if (!notificationBaselineReady || message.optBoolean("isMine")) continue;
                boolean mentioned=RoomRules.mentioned(message.optString("text"),myDisplayName);
                if(blockedSenders().contains(message.optString("senderId")))continue;
                boolean alert=RoomState.alert(this,roomId,mentioned);
                incoming |= alert;
                if (!visible && !HuskyPush.registered(this, roomId)) {
                    String body = message.optString("displayName", "Member") + ": "
                        + ("gif".equals(message.optString("kind"))
                            ? "Sent a GIF/Sticker" : message.optString("text", ""));
                    RoomState.receive(this,roomId,id,message.optLong("createdAt"),body,room.optBoolean("hasPassword"));
                    if(alert)HuskyNotifications.postSystemNotification(this,room.optString("name","Husky"),body,roomId+":"+id,room.optBoolean("hasPassword"),mentioned);
                }
            }
            notificationBaselineReady = true;
            if (incoming && visible) {
                playNotificationSound();
                HuskyNotifications.vibrateForegroundMessage(this);
            }
        }

        Map<Long, JSONObject> byId = new HashMap<>();
        if (entries != null) {
            for (int i = 0; i < entries.length(); i++) {
                JSONObject m = entries.optJSONObject(i);
                if (m != null) byId.put(m.optLong("id"), m);
            }
        }

        boolean nearBottom = messages.getHeight() - thread.getHeight() - thread.getScrollY() < dp(80);
        int scrollPosition = thread.getScrollY();
        Set<String> blocked = blockedSenders();
        Set<Long> wanted = new HashSet<>();
        for (JSONObject message : byId.values()) {
            if ("event".equals(message.optString("kind")) || message.optBoolean("isMine")
                || !blocked.contains(message.optString("senderId"))) wanted.add(message.optLong("id"));
        }
        for (Long oldId : new HashSet<>(messageViews.keySet())) {
            if (!wanted.contains(oldId)) {
                messages.removeView(messageViews.remove(oldId));
                messageViewKeys.remove(oldId);
            }
        }
        if (messageViews.isEmpty()) messages.removeAllViews();
        int messageIndex = 0;
        int days = 0;
        java.time.LocalDate previousDay = null;
        java.time.ZoneId zone = java.time.ZoneId.systemDefault();

        if (entries == null || entries.length() == 0) {
            TextView empty = label("No messages yet. Say hello!", 13, cMuted());
            empty.setBackground(shape(cEvent(), 12));
            empty.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.gravity = Gravity.CENTER_HORIZONTAL;
            messages.addView(empty, lp);
        } else {
            int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
            for (int i = 0; i < entries.length(); i++) {
                JSONObject message = entries.optJSONObject(i);
                if (message == null) continue;
                String kind = message.optString("kind", "text");
                if (!wanted.contains(message.optLong("id"))) continue;
                long messageId = message.optLong("id");
                long timestamp = message.optLong("createdAt");
                if (timestamp > 0) {
                    java.time.LocalDate day = java.time.Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate();
                    if (!day.equals(previousDay)) {
                        if (days == dayLabels.size()) {
                            TextView chip = label("", 12, cMuted(), true);
                            chip.setBackground(shape(cEvent(), 10));
                            chip.setPadding(dp(10), dp(4), dp(10), dp(4));
                            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                            lp.gravity = Gravity.CENTER_HORIZONTAL;
                            lp.setMargins(0, dp(8), 0, dp(8));
                            chip.setLayoutParams(lp);
                            dayLabels.add(chip);
                        }
                        TextView chip = dayLabels.get(days++);
                        if (!day.equals(chip.getTag())) {
                            chip.setTag(day);
                            chip.setText(day.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM uuuu")));
                        }
                        placeMessageView(chip, messageIndex++);
                        previousDay = day;
                    }
                }
                JSONObject quoted = byId.get(message.optLong("replyToId"));
                String viewKey = message.toString() + (quoted == null ? "" : quoted.toString());
                View existing = messageViews.get(messageId);
                if (existing != null && viewKey.equals(messageViewKeys.get(messageId))) {
                    placeMessageView(existing, messageIndex++);
                    continue;
                }
                if ("event".equals(kind)) {
                    TextView event = label(message.optString("text"), 12, cMuted());
                    event.setBackground(shape(cEvent(), 10));
                    event.setPadding(dp(10), dp(4), dp(10), dp(4));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                    lp.gravity = Gravity.CENTER_HORIZONTAL;
                    lp.setMargins(0, dp(4), 0, dp(4));
                    event.setLayoutParams(lp);
                    rememberMessageView(messageId, viewKey, event, messageIndex++);
                    continue;
                }
                boolean mine = message.optBoolean("isMine");
                if (!mine && blocked.contains(message.optString("senderId"))) continue;

                MessageBubble bubble = new MessageBubble(message, touchSlop);
                bubble.content.setBackground(shape(mine ? cOutgoing() : cCard(), 14));
                bubble.content.setElevation(dp(1));
                bubble.content.setPadding(dp(11), dp(7), dp(11), dp(6));
                bubble.setLayoutParams(bubbleLayout(mine));

                String sender = message.optString("displayName", "Member");
                TextView senderView = null;
                if (!mine) {
                    String senderLabel = sender + ("admin".equals(message.optString("role")) ? " · ADMIN" : "");
                    senderView = label(senderLabel, 12, cAccent(), true);
                    ChatText.badge(senderView, sender);
                    bubble.content.addView(senderView);
                }

                long rId = message.optLong("replyToId");
                if (rId > 0 && byId.containsKey(rId)) {
                    JSONObject parent = byId.get(rId);
                    LinearLayout quote = column();
                    quote.setBackground(shape(0x14000000, 8));
                    quote.setPadding(dp(8), dp(4), dp(8), dp(4));
                    quote.addView(label(parent.optString("displayName", "Member"), 11, cAccent(), true));
                    String parentText = "gif".equals(parent.optString("kind")) ? "GIF / Sticker" : parent.optString("text", "");
                    TextView quoteText = label("", 12, cMuted());
                    quoteText.setText(ChatText.render(parentText));
                    quote.addView(quoteText);
                    bubble.content.addView(quote);
                    bubble.content.addView(space(3));
                }

                TextView bodyView = null;
                if ("gif".equals(kind)) {
                    String gifUrl = message.optString("gifUrl", "");
                    if (gifUrl.startsWith("https://")) {
                        ImageView img = new ImageView(this);
                        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        img.setAdjustViewBounds(true);
                        LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(dp(190), dp(140));
                        bubble.content.addView(img, imgLp);
                        MediaLoader.load(img, gifUrl);
                    }
                    String caption = message.optString("text", "");
                    if (!caption.isEmpty()) {
                        bodyView = label("", 14, cInk());
                        bodyView.setText(ChatText.render(caption));
                        bubble.content.addView(bodyView);
                    }
                } else {
                    bodyView = label("", 15, cInk());
                    bodyView.setText(ChatText.render(message.optString("text")));
                    Linkify.addLinks(bodyView, Linkify.WEB_URLS);
                    bodyView.setLinkTextColor(cLink());
                    bodyView.setMovementMethod(LinkMovementMethod.getInstance());
                    bubble.content.addView(bodyView);
                }
                bubble.setTag(new SearchableMessage(messageId, sender, senderView, bodyView));

                LinearLayout footer = row();
                footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                if (message.optLong("createdAt") > 0) {
                    String stamp = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(message.optLong("createdAt")))
                        + (message.optLong("editedAt") > 0 ? " · edited" : "");
                    TextView time = label(stamp, 13, cMuted());
                    time.setGravity(Gravity.END);
                    footer.addView(time);
                }
                if (mine) {
                    TextView sent = label("✓", 13, cMuted());
                    sent.setPadding(dp(4), 0, 0, 0);
                    sent.setContentDescription("Sent");
                    footer.addView(sent);
                }
                if (footer.getChildCount() > 0) bubble.content.addView(footer);
                bubble.setReactionBadge(reactionBadge(message));

                rememberMessageView(messageId, viewKey, bubble, messageIndex++);
            }
        }
        while (dayLabels.size() > days) messages.removeView(dayLabels.remove(dayLabels.size() - 1));
        appendPendingMessages();
        if (selectedBubble != null && selectedBubble.getParent() != messages) clearMessageSelection();
        if (roomSearch != null) {
            if (roomSearch.pattern != null) roomSearch.refresh(false);
        } else if (firstThread) {
            ScrollView openingThread = thread;
            LinearLayout openingMessages = messages;
            openingThread.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    openingThread.getViewTreeObserver().removeOnPreDrawListener(this);
                    if (openingThread == thread && openingThread.isAttachedToWindow() && roomSearch == null) {
                        // With layout complete, scroll directly before any messages are drawn.
                        openingThread.scrollTo(0, Math.max(0, openingMessages.getBottom()
                            + openingThread.getPaddingBottom() - openingThread.getHeight()));
                    }
                    return true;
                }
            });
        } else {
            thread.post(() -> {
                if (roomSearch != null) return;
                if (nearBottom) thread.fullScroll(View.FOCUS_DOWN);
                else thread.scrollTo(0, scrollPosition);
            });
        }
    }

    private void placeMessageView(View view, int index) {
        if (view.getParent() == messages && messages.indexOfChild(view) == index) return;
        if (view.getParent() == messages) messages.removeView(view);
        messages.addView(view, Math.min(index, messages.getChildCount()));
    }

    private void rememberMessageView(long id, String key, View view, int index) {
        View old = messageViews.put(id, view);
        if (old != null) messages.removeView(old);
        messageViewKeys.put(id, key);
        placeMessageView(view, index);
    }

    private TextView reactionBadge(JSONObject message) {
        JSONArray reactions = message.optJSONArray("reactions");
        if (reactions == null || reactions.length() == 0) return null;
        List<String> emojis = new ArrayList<>();
        List<String> counts = new ArrayList<>();
        int total = 0;
        for (int i = 0; i < reactions.length(); i++) {
            JSONObject reaction = reactions.optJSONObject(i);
            if (reaction == null || reaction.optInt("count") <= 0) continue;
            String emoji = reaction.optString("emoji");
            int count = reaction.optInt("count");
            emojis.add(emoji);
            counts.add(emoji + " " + count);
            total += count;
        }
        if (emojis.isEmpty()) return null;
        String summary = String.join(" ", emojis.subList(0, Math.min(2, emojis.size())));
        if (total > 1) summary += " " + total;
        TextView badge = label(summary, 11, cInk());
        badge.setBackground(shape(cEvent(), 10));
        badge.setIncludeFontPadding(false);
        badge.setPadding(dp(5), 0, dp(5), 0);
        badge.setContentDescription(total + " reactions. Tap to view or change.");
        badge.setOnClickListener(v -> {
            if (emojis.size() == 1) toggleReaction(message.optLong("id"), emojis.get(0));
            else roomAwareDialog().setTitle("Reactions").setItems(counts.toArray(new String[0]),
                (dialog, which) -> toggleReaction(message.optLong("id"), emojis.get(which))).show();
        });
        return badge;
    }

    private final class MessageBubble extends FrameLayout {
        private final JSONObject message;
        private final LinearLayout content;
        private TextView badge;
        private final int touchSlop;
        private final Runnable hold = this::performLongClick;
        private float downX;
        private float downY;
        private boolean swiping;
        private boolean held;
        private boolean buzzed;

        MessageBubble(JSONObject message, int touchSlop) {
            super(MainActivity.this);
            this.message = message;
            this.touchSlop = touchSlop;
            content = column();
            addView(content, new FrameLayout.LayoutParams(-2, -2));
            setClipChildren(false);
            setOnClickListener(view -> {
                if (selectedBubble == this) clearMessageSelection();
                else selectMessage(this, false);
            });
            setOnLongClickListener(view -> {
                if (!held && !swiping) {
                    held = true;
                    selectMessage(this, true);
                }
                return true;
            });
        }

        void setReactionBadge(TextView reaction) {
            if (reaction == null) return;
            badge = reaction;
            badge.setTranslationZ(content.getZ() + dp(1));
            // Reuse the usual bottom margin and give the rest of the badge its own clearance.
            LinearLayout.LayoutParams row = (LinearLayout.LayoutParams) getLayoutParams();
            row.bottomMargin -= dp(3);
            addView(badge, new FrameLayout.LayoutParams(-2, -2));
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            content.measure(widthSpec, heightSpec);
            int width = content.getMeasuredWidth();
            int height = content.getMeasuredHeight();
            if (badge != null) {
                badge.measure(View.MeasureSpec.makeMeasureSpec(dp(96), View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                height = reactionTop(height) + badge.getMeasuredHeight();
            }
            setMeasuredDimension(width, height);
        }

        private int reactionTop(int contentHeight) {
            return contentHeight - dp(3);
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int width = getWidth(), contentHeight = content.getMeasuredHeight();
            content.layout(0, 0, width, contentHeight);
            if (badge == null) return;
            int badgeWidth = badge.getMeasuredWidth();
            int x = message.optBoolean("isMine") ? width - badgeWidth - dp(5) : dp(5);
            int y = reactionTop(contentHeight);
            int badgeBottom = y + badge.getMeasuredHeight();
            badge.layout(x, y, x + badgeWidth, badgeBottom);
            setTouchDelegate(new TouchDelegate(new Rect(Math.max(0, x), Math.max(0, y - dp(8)),
                Math.min(width, x + badgeWidth), Math.min(getHeight(), badgeBottom)), badge));
        }

        private void cancelChildGesture(MotionEvent event) {
            MotionEvent cancel = MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
        }

        @Override public boolean dispatchTouchEvent(MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    downX = event.getRawX();
                    downY = event.getRawY();
                    swiping = held = buzzed = false;
                    animate().cancel();
                    setTranslationX(0f);
                    postDelayed(hold, ViewConfiguration.getLongPressTimeout());
                }
                case MotionEvent.ACTION_MOVE -> {
                    float dx = event.getRawX() - downX;
                    float dy = event.getRawY() - downY;
                    if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                        removeCallbacks(hold);
                        cancelLongPress();
                    }
                    if (!swiping && dx > touchSlop && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                        swiping = true;
                        cancelChildGesture(event);
                        getParent().requestDisallowInterceptTouchEvent(true);
                        clearMessageSelection();
                    }
                    if (swiping) {
                        float offset = Math.max(0f, Math.min(dp(64), dx));
                        setTranslationX(offset);
                        if (!buzzed && offset >= dp(40)) {
                            buzzed = true;
                            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                        return true;
                    }
                }
                case MotionEvent.ACTION_POINTER_DOWN -> removeCallbacks(hold);
                case MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(hold);
                    if (swiping) {
                        boolean reply = event.getActionMasked() == MotionEvent.ACTION_UP && getTranslationX() >= dp(40);
                        animate().translationX(0f).setDuration(140).start();
                        getParent().requestDisallowInterceptTouchEvent(false);
                        swiping = false;
                        if (reply) startReply(message);
                        return true;
                    }
                    if (held && event.getActionMasked() == MotionEvent.ACTION_UP) {
                        cancelChildGesture(event);
                        return true;
                    }
                }
            }
            return super.dispatchTouchEvent(event);
        }

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(hold);
            super.onDetachedFromWindow();
        }
    }

    private void selectMessage(MessageBubble bubble, boolean showActions) {
        if (roomSearch != null) roomSearch.close();
        clearMessageSelection();
        selectedBubble = bubble;
        JSONObject message = bubble.message;
        long id = message.optLong("id");
        boolean mine = message.optBoolean("isMine");
        if (showActions) {
            bubble.content.setForeground(shape(0x3325d366, 14));
            LinearLayout toolbar = row();
            toolbar.addView(selectionAction("←", "Clear selection", this::clearMessageSelection));
            toolbar.addView(label("1 selected", 15, WHITE), new LinearLayout.LayoutParams(0, -2, 1));
            if (!message.optString("text").isEmpty()) {
                toolbar.addView(selectionAction("Select", "Select text", () -> {
                    clearMessageSelection();
                    TextView selectable = label("", 16, cInk());
                    selectable.setText(ChatText.render(message.optString("text")));
                    selectable.setPadding(dp(20), dp(16), dp(20), dp(16));
                    selectable.setTextIsSelectable(true);
                    ChatText.selection(this, selectable);
                    ScrollView scroll = new ScrollView(this);
                    scroll.addView(selectable);
                    roomAwareDialog().setTitle("Select text").setView(scroll)
                        .setPositiveButton("Done", null).show();
                }));
            }
            if (mine && "text".equals(message.optString("kind", "text"))) {
                toolbar.addView(selectionAction("Edit", "Edit message", () -> {
                    clearMessageSelection();
                    showEditMessageDialog(id, message.optString("text"));
                }));
            }
            if (mine || "admin".equals(myRole)) {
                toolbar.addView(selectionAction("Delete", "Delete message", () -> {
                    clearMessageSelection();
                    confirmMessageDeletion(id);
                }));
            }
            regularChatHeader.setVisibility(View.GONE);
            selectionHeader = toolbar;
            chatTopBar.addView(toolbar);
        }

        LinearLayout picker = row();
        picker.setBackground(shape(cCard(), 20));
        picker.setElevation(dp(6));
        for (String emoji : REACTIONS) {
            TextView option = label(emoji, 20, cInk());
            option.setGravity(Gravity.CENTER);
            option.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(44)));
            option.setContentDescription("React " + emoji);
            option.setOnClickListener(v -> {
                clearMessageSelection();
                toggleReaction(id, emoji);
            });
            picker.addView(option);
        }
        if (!showActions && !mine) {
            TextView safety = label("⋯", 18, cInk(), true);
            safety.setGravity(Gravity.CENTER);
            safety.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(44)));
            safety.setContentDescription("Safety options");
            safety.setOnClickListener(v -> {
                clearMessageSelection();
                showMessageSafetyOptions(message);
            });
            picker.addView(safety);
        }
        selectionPicker = picker;
        picker.setAlpha(0f);
        chatFrame.addView(picker, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT));
        picker.post(this::positionReactionPicker);
    }

    private TextView selectionAction(String title, String description, Runnable action) {
        TextView view = label(title, 15, WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(10), 0, dp(10), 0);
        view.setMinWidth(dp(48));
        view.setMinHeight(dp(48));
        view.setContentDescription(description);
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private void positionReactionPicker() {
        if (selectedBubble == null || selectionPicker == null || selectionPicker.getWidth() == 0) return;
        int[] offset = new int[2];
        int[] anchor = new int[2];
        int[] viewport = new int[2];
        chatFrame.getLocationInWindow(offset);
        selectedBubble.getLocationInWindow(anchor);
        thread.getLocationInWindow(viewport);
        int top = viewport[1] - offset[1];
        int bottom = top + thread.getHeight();
        int bubbleTop = anchor[1] - offset[1];
        int bubbleBottom = bubbleTop + selectedBubble.getHeight();
        if (bubbleBottom <= top || bubbleTop >= bottom) {
            selectionPicker.setVisibility(View.INVISIBLE);
            return;
        }
        int height = selectionPicker.getHeight();
        int x = anchor[0] - offset[0] + (selectedBubble.getWidth() - selectionPicker.getWidth()) / 2;
        int y = bubbleTop - height - dp(3);
        if (y < top) y = Math.min(bubbleBottom + dp(3), bottom - height);
        selectionPicker.setTranslationX(Math.max(0, Math.min(x, chatFrame.getWidth() - selectionPicker.getWidth())));
        selectionPicker.setTranslationY(Math.max(top, y));
        selectionPicker.setAlpha(1f);
        selectionPicker.setVisibility(View.VISIBLE);
    }

    private void clearMessageSelection() {
        if (selectedBubble == null) return;
        selectedBubble.content.setForeground(null);
        selectedBubble = null;
        chatFrame.removeView(selectionPicker);
        if (selectionHeader != null) chatTopBar.removeView(selectionHeader);
        selectionPicker = null;
        selectionHeader = null;
        regularChatHeader.setVisibility(View.VISIBLE);
    }

    private void confirmMessageDeletion(long messageId) {
        String code = roomId, key = roomAdminKey;
        roomAwareDialog().setTitle("Delete message?")
            .setMessage("This removes the message for everyone in the room.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete", (dialog, which) -> {
                if (!code.equals(roomId)) return;
                run(() -> api.request("DELETE", "rooms/" + code + "/messages/" + messageId, null, key),
                    data -> { rendered = ""; refreshChat(); }, this::showErrorToast);
            }).show();
    }

    private void startReply(JSONObject message) {
        replyToId = message.optLong("id");
        String preview = "gif".equals(message.optString("kind")) ? "GIF / Sticker" : message.optString("text", "");
        replyBannerText.setText("Replying to " + message.optString("displayName", "Member") + ": " + ChatText.render(preview));
        replyBanner.setVisibility(View.VISIBLE);
        if (composer != null) {
            composer.requestFocus();
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) imm.showSoftInput(composer, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    private void showMessageSafetyOptions(JSONObject message) {
        long msgId = message.optLong("id");
        boolean mine = message.optBoolean("isMine");
        String sender = message.optString("senderId");

        LinearLayout sheet = column();
        sheet.setPadding(dp(16), dp(10), dp(16), dp(8));

        AlertDialog dialog = roomAwareDialog().setTitle("Message options").setView(sheet)
            .setNegativeButton("Close", null).create();

        if (!mine) {
            sheet.addView(space(6));
            sheet.addView(waButton("Report message", false, () -> {
                dialog.dismiss();
                String details = "Room code: " + roomId + "\nMessage ID: " + msgId
                    + "\nSender: " + message.optString("displayName").replaceAll("[\\r\\n]", " ")
                    + "\n\nDescribe what happened:\n";
                openSupportEmail("Husky message report", details);
            }));
            if (!sender.isEmpty()) {
                sheet.addView(space(6));
                sheet.addView(waButton("Block sender on this phone", false, () -> {
                    dialog.dismiss();
                    Set<String> updated = new HashSet<>(blockedSenders());
                    updated.add(sender);
                    getPreferences(MODE_PRIVATE).edit().putStringSet("blocked:" + accountKey(), updated).apply();
                    if (currentThread != null) { rendered = ""; displayThread(currentThread); }
                    toast("Sender hidden on this phone.");
                }));
            }
        }
        if (sheet.getChildCount() == 0) {
            sheet.addView(label("No actions available for this message.", 14, cMuted()));
        }
        dialog.show();
    }

    private void showEditMessageDialog(long msgId, String currentText) {
        EditText input = field("Edit message", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 255);
        input.setText(currentText);
        ChatText.selection(this, input);
        LinearLayout box = column();
        box.setPadding(dp(16), dp(8), dp(16), dp(4));
        box.addView(input);
        roomAwareDialog()
            .setTitle("Edit message")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                String text = value(input);
                if (text.isEmpty()) { toast("Message cannot be empty."); return; }
                run(() -> api.request("PATCH", "rooms/" + roomId + "/messages/" + msgId, json("text", text), roomAdminKey),
                    res -> { rendered = ""; refreshChat(); }, this::showErrorToast);
            })
            .show();
    }

    private void toggleReaction(long msgId, String emoji) {
        run(() -> api.request("POST", "rooms/" + roomId + "/messages/" + msgId + "/reactions", json("emoji", emoji), roomAdminKey),
            d -> { rendered = ""; refreshChat(); }, this::showErrorToast);
    }

    private void clearReply() {
        replyToId = 0;
        if (replyBanner != null) replyBanner.setVisibility(View.GONE);
    }

    private void updateUsernameButton() {
        if (topUsernameBtn == null) return;
        topUsernameBtn.setText(myDisplayName);
        topUsernameBtn.setContentDescription(myDisplayName + ". Generate a new room username");
    }

    private void regenerateUsername() {
        if (roomId == null || busy) return;
        String id = roomId, key = roomAdminKey;
        runSilent(() -> api.request("PATCH", "rooms/" + id + "/username", json("generate", true), key),
            res -> {
                myDisplayName = res.optString("displayName", myDisplayName);
                updateUsernameButton();
                toast("Username: " + myDisplayName);
                rendered = "";
                refreshChat();
            }, this::showErrorToast);
    }

    private void showRenameDialog() {
        EditText input = field("New username (2–24 chars)", InputType.TYPE_CLASS_TEXT, 24);
        input.setText(myDisplayName);
        LinearLayout box = column();
        box.setPadding(dp(16), dp(8), dp(16), dp(4));
        box.addView(input);
        roomAwareDialog()
            .setTitle("Edit username")
            .setView(box)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save", (d, w) -> {
                String next = value(input);
                if (next.length() < 2) { toast("Username must be at least 2 characters."); return; }
                run(() -> api.request("PATCH", "rooms/" + roomId + "/username", json("displayName", next), roomAdminKey),
                    res -> {
                        myDisplayName = res.optString("displayName", next);
                        updateUsernameButton();
                        toast("Username updated to " + myDisplayName);
                        rendered = "";
                        refreshChat();
                    }, this::showErrorToast);
            })
            .show();
    }

    private void showPeopleMenu(View anchor) {
        if (currentThread == null) { toast("Loading members…"); return; }
        JSONArray membersArr = currentThread.optJSONArray("members");
        if (membersArr == null || membersArr.length() == 0) { toast("No members loaded."); return; }
        if (closePeopleMenu != null) closePeopleMenu.run();
        hideKeyboard();
        boolean isAdmin = "admin".equals(myRole);
        long nowMs = System.currentTimeMillis();

        String title = "People here (" + membersArr.length() + ")";
        LinearLayout list = column();
        list.setPadding(dp(12), dp(8), dp(12), dp(8));
        TextView heading = label(title, 15, cInk(), true);
        heading.setAccessibilityHeading(true);
        heading.setPadding(dp(4), dp(6), dp(4), dp(6));
        list.addView(heading);

        for (int i = 0; i < membersArr.length(); i++) {
            JSONObject m = membersArr.optJSONObject(i);
            if (m == null) continue;
            String mName = m.optString("displayName", "Member");
            String vId = m.optString("visitorId");
            String role = m.optString("role", "member");
            boolean muted = m.optBoolean("muted");
            boolean mCreator = m.optBoolean("isCreator");
            boolean online = nowMs - m.optLong("lastSeen") < 30000;

            LinearLayout rowView = row();
            rowView.setPadding(dp(4), dp(8), dp(4), dp(8));
            String line = mName + ("admin".equals(role) ? " · ADMIN" : "") + (muted ? " · MUTED" : "");
            LinearLayout info = column();
            info.addView(label(line, 15, cInk(), true));
            info.addView(label(online ? "● online" : "away", 12, online ? cAccent() : cMuted()));
            rowView.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

            if (isAdmin && !mName.equals(myDisplayName)) {
                TextView mod = label("Manage", 13, cAccent(), true);
                mod.setBackground(shape(cHomeSearch(), 8));
                mod.setPadding(dp(10), dp(6), dp(10), dp(6));
                mod.setMinHeight(dp(48));
                mod.setGravity(Gravity.CENTER);
                mod.setOnClickListener(v -> {
                    if (busy) return;
                    closePeopleMenu.run();
                    showMemberModerationDialog(vId, mName, muted, "admin".equals(role), mCreator);
                });
                rowView.addView(mod);
            }
            list.addView(rowView);
        }

        // Keep names in the chat window so they inherit the room's screenshot protection.
        FrameLayout roomFrame = chatFrame;
        int[] anchorPosition = new int[2];
        int[] framePosition = new int[2];
        anchor.getLocationInWindow(anchorPosition);
        roomFrame.getLocationInWindow(framePosition);
        int margin = dp(8);
        int width = Math.min(dp(288), roomFrame.getWidth() - margin * 2);
        int top = anchorPosition[1] - framePosition[1] + anchor.getHeight();
        WindowInsetsCompat windowInsets = ViewCompat.getRootWindowInsets(roomFrame);
        int bottomInset = windowInsets == null ? 0 : windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
        int maxHeight = Math.min(dp(336), roomFrame.getHeight() - top - bottomInset - margin);
        if (width <= 0 || maxHeight <= 0) return;
        int left = anchorPosition[0] - framePosition[0] + anchor.getWidth() - width;

        ScrollView panel = new ScrollView(this);
        panel.setBackground(shape(cCard(), 12));
        panel.setClipToOutline(true);
        panel.setElevation(dp(8));
        panel.setClickable(true);
        panel.setAccessibilityPaneTitle(title);
        panel.addView(list);
        panel.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(maxHeight, View.MeasureSpec.AT_MOST));

        FrameLayout overlay = new FrameLayout(this);
        overlay.setOnClickListener(v -> closePeopleMenu.run());
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(width, panel.getMeasuredHeight(),
            Gravity.TOP | Gravity.LEFT);
        position.topMargin = top;
        position.leftMargin = Math.max(margin, Math.min(left, roomFrame.getWidth() - width - margin));
        overlay.addView(panel, position);
        View roomPage = roomFrame.getChildAt(0);
        int accessibility = roomPage.getImportantForAccessibility();
        roomPage.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        closePeopleMenu = () -> {
            closePeopleMenu = null;
            roomFrame.removeView(overlay);
            roomPage.setImportantForAccessibility(accessibility);
        };
        roomFrame.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
    }

    private void showMemberModerationDialog(String targetId, String name, boolean muted, boolean isTargetAdmin, boolean isTargetCreator) {
        LinearLayout actions = column();
        actions.setPadding(dp(16), dp(8), dp(16), dp(4));
        AlertDialog dialog = roomAwareDialog()
            .setTitle("Moderate " + name)
            .setView(actions)
            .setNegativeButton("Cancel", null)
            .create();

        actions.addView(waButton(muted ? "Unmute" : "Mute", false, () -> {
            dialog.dismiss();
            run(() -> api.request("POST", "rooms/" + roomId + "/" + (muted ? "unmute" : "mute"), json("targetId", targetId), roomAdminKey),
                d -> { toast(name + (muted ? " unmuted" : " muted")); refreshChat(); }, this::showErrorToast);
        }));
        if (!isTargetCreator) {
            actions.addView(space(6));
            actions.addView(waButton(isTargetAdmin ? "Demote from admin" : "Promote to admin", false, () -> {
                dialog.dismiss();
                if (isTargetAdmin) {
                    run(() -> api.request("DELETE", "rooms/" + roomId + "/admins/" + Uri.encode(targetId), null, roomAdminKey),
                        d -> { toast(name + " demoted."); refreshChat(); }, this::showErrorToast);
                } else {
                    run(() -> api.request("POST", "rooms/" + roomId + "/admins", json("targetId", targetId), roomAdminKey),
                        res -> roomAwareDialog()
                            .setTitle("Admin key for " + name)
                            .setMessage("Share this admin password privately:\n\n" + res.optString("adminKey"))
                            .setPositiveButton("Copy", (d2, w2) -> copyText("Admin password", res.optString("adminKey")))
                            .setNegativeButton("OK", null)
                            .show(), this::showErrorToast);
                }
            }));
            actions.addView(space(6));
            actions.addView(waButton("Block from room", false, () -> {
                dialog.dismiss();
                run(() -> api.request("POST", "rooms/" + roomId + "/block", json("targetId", targetId), roomAdminKey),
                    d -> { toast(name + " blocked."); refreshChat(); }, this::showErrorToast);
            }));
        }
        dialog.show();
    }

    private void showRoomInfoDialog() {
        JSONObject room = currentThread != null ? currentThread.optJSONObject("room") : null;
        String title = room != null ? room.optString("name", roomId) : roomId;
        String desc = room != null ? room.optString("description", "") : "";
        String rules = room != null ? room.optString("rules", "") : "";
        String msg = "Room code: " + roomId
            + (room != null ? "\nCreated by: " + room.optString("creatorName") : "")
            + "\nYour role: " + ("admin".equals(myRole) ? "ADMIN" : "GUEST")
            + "\nAccess: " + (room != null && room.optBoolean("hasPassword") ? "Password protected" : "Open room")
            + (desc.isEmpty() ? "" : "\n\nDescription:\n" + desc)
            + (rules.isEmpty() ? "" : "\n\nRules:\n" + rules);
        AlertDialog.Builder b = roomAwareDialog()
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Copy code", (d, w) -> copyText("Room code", roomId))
            .setNegativeButton("Close", null);
        if ("admin".equals(myRole)) {
            b.setNeutralButton("Room settings", (d, w) -> showRoomSettingsScreen());
        }
        b.show();
    }

    private void showRoomSettingsScreen() {
        JSONObject room = currentThread != null ? currentThread.optJSONObject("room") : null;
        if (roomId == null || !"admin".equals(myRole)) return;
        String code = roomId;
        String key = roomAdminKey;
        LinearLayout form = openScreen("Room settings", "");
        EditText name = field("Room name", InputType.TYPE_CLASS_TEXT, 48);
        if (room != null) name.setText(room.optString("name", ""));
        EditText desc = field("Description", InputType.TYPE_CLASS_TEXT, 180);
        if (room != null) desc.setText(room.optString("description", ""));
        EditText rules = field("Room rules", InputType.TYPE_CLASS_TEXT, 500);
        if (room != null) rules.setText(room.optString("rules", ""));
        int minsLeft = room == null ? 60 : (int) Math.min(43200,
            Math.max(1, (room.optLong("expiresAt") - System.currentTimeMillis()) / 60000));
        EditText newPass = field("New password (optional)", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, 64);

        form.addView(name);
        form.addView(desc);
        form.addView(rules);
        NumberPicker[] expiry = addExpiryWheels(form, minsLeft);
        form.addView(newPass);
        boolean owner = room != null && room.optBoolean("isYourRoom") && room.has("showJoinNotices");
        CheckBox joins = owner ? noticeOption("Show when members join", room.optBoolean("showJoinNotices")) : null;
        CheckBox leaves = owner ? noticeOption("Show when members leave", room.optBoolean("showLeaveNotices")) : null;
        if (owner) {
            form.addView(space(14));
            form.addView(label("Chat notices", 15, cAccent(), true));
            form.addView(joins);
            form.addView(leaves);
        }

        if (currentThread != null) {
            JSONArray activity = currentThread.optJSONArray("activity");
            if (activity != null && activity.length() > 0) {
                form.addView(space(10));
                form.addView(label("Recent admin activity", 13, cAccent(), true));
                int max = Math.min(8, activity.length());
                for (int i = activity.length() - 1; i >= activity.length() - max; i--) {
                    JSONObject item = activity.optJSONObject(i);
                    if (item != null) form.addView(label("• " + item.optString("text"), 12, cMuted()));
                }
            }
        }

        form.addView(space(12));
        form.addView(waButton("Save", true, () -> {
            int mins = expiryMinutes(expiry);
            if (mins < 1) { toast("Choose at least 1 minute."); return; }
            JSONObject settingsBody = json("name", value(name), "description", value(desc), "rules", value(rules), "expiresMinutes", mins);
            boolean showJoins = owner && joins.isChecked();
            boolean showLeaves = owner && leaves.isChecked();
            String pass = newPass.getText().toString();
            if (!pass.isEmpty() && pass.length() < 8) { toast("Password must be at least 8 characters."); return; }
            runSilent(() -> {
                if (owner) settingsBody.put("showJoinNotices", showJoins).put("showLeaveNotices", showLeaves);
                JSONObject res = api.request("PATCH", "rooms/" + code + "/settings", settingsBody, key);
                if (!pass.isEmpty()) api.request("PUT", "rooms/" + code + "/password", json("password", pass), key);
                return res;
            }, res -> {
                navigateBack();
                toast("Settings saved.");
                refreshChat();
            }, this::showErrorToast);
        }));
        if (amCreator) {
            form.addView(waButton("Delete room", false, () -> roomAwareDialog()
                .setTitle("Delete room permanently?")
                .setMessage("All messages and members will be removed.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", (dialog, which) -> runSilent(
                    () -> api.request("DELETE", "rooms/" + code, null, key),
                    res -> { toast("Room deleted."); showRooms(); }, this::showErrorToast))
                .show()));
        }
    }

    private void leaveRoom(boolean sendRequest) {
        String leavingId = roomId;
        String key = roomAdminKey;
        roomId = null;
        roomAdminKey = "";
        main.removeCallbacks(refresh);
        if (sendRequest && leavingId != null) {
            HuskyPush.forgetRoom(this,leavingId);
            requests.execute(() -> {
                try { api.request("POST", "rooms/" + leavingId + "/leave", json(), key); HuskyPush.sync(this,api); } catch (Exception ignored) {}
            });
        }
        showRooms();
    }

    private Set<String> blockedSenders() {
        return getPreferences(MODE_PRIVATE).getStringSet("blocked:" + accountKey(), Set.of());
    }

    private void shareInvite() {
        if (roomId == null) return;
        if ("admin".equals(myRole)) {
            run(() -> api.request("POST", "rooms/" + roomId + "/invite", json(), roomAdminKey), data -> {
                String token = data.optString("inviteToken", "");
                String url = token.isEmpty()
                    ? api.host() + "/?room=" + roomId
                    : api.host() + "/?room=" + roomId + "&invite=" + Uri.encode(token);
                Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, "Join Husky room " + roomId + "\n" + url);
                startActivity(Intent.createChooser(share, "Share room invite"));
            }, this::showErrorToast);
        } else {
            String invitation = "Join Husky room " + roomId + "\n" + api.host() + "/?room=" + roomId;
            Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, invitation);
            startActivity(Intent.createChooser(share, "Share room invite"));
        }
    }

    private static final class PendingMessage {
        final String id = UUID.randomUUID().toString();
        final String kind;
        final String text;
        final String gifUrl;
        final long replyToId;
        final long createdAt = System.currentTimeMillis();
        boolean inFlight;
        boolean safeToRetry = true;

        PendingMessage(String kind, String text, String gifUrl, long replyToId) {
            this.kind = kind;
            this.text = text;
            this.gifUrl = gifUrl;
            this.replyToId = replyToId;
        }
    }

    private void send() {
        if (sending || roomId == null || !composer.isEnabled()) return;
        String text = composer.getText().toString().trim();
        if (text.isEmpty()) return;
        PendingMessage message = new PendingMessage("text", text, "", replyToId);
        composer.setText("");
        clearReply();
        appendPendingSend(message);
    }

    private void appendPendingSend(PendingMessage message) {
        pendingMessages.computeIfAbsent(pendingRoomKey, ignored -> new ArrayList<>()).add(message);
        submitPendingMessage(message);
        ScrollView activeThread = thread;
        activeThread.post(() -> {
            if (activeThread == thread) activeThread.fullScroll(View.FOCUS_DOWN);
        });
    }

    private void appendPendingMessages() {
        if (pendingRoomKey == null) return;
        for (PendingMessage message : pendingMessages.getOrDefault(pendingRoomKey, List.of())) {
            View view = pendingViews.computeIfAbsent(message, this::pendingBubble);
            placeMessageView(view, messages.getChildCount());
        }
    }

    private View pendingBubble(PendingMessage message) {
        LinearLayout bubble = column();
        bubble.setBackground(shape(cOutgoing(), 14));
        bubble.setPadding(dp(11), dp(7), dp(11), dp(6));
        bubble.setLayoutParams(bubbleLayout(true));
        TextView pendingBody = label("", 15, cInk());
        pendingBody.setText("gif".equals(message.kind) ? "GIF / Sticker" : ChatText.render(message.text));
        bubble.addView(pendingBody);
        LinearLayout footer = row();
        footer.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        String timestamp = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(message.createdAt));
        footer.addView(label(timestamp, 13, cMuted()));
        TextView state = label(message.inFlight ? "◷" : "!", 16, message.inFlight ? cMuted() : cDanger(), true);
        state.setPadding(dp(8), 0, dp(3), 0);
        state.setContentDescription(message.inFlight ? "Sending" : message.safeToRetry
            ? "Send failed. Tap to retry." : "Delivery unconfirmed. Tap for options.");
        if (!message.inFlight) {
            View.OnClickListener retry = view -> {
                if (sending || !composer.isEnabled()) return;
                if (message.safeToRetry) submitPendingMessage(message);
                else roomAwareDialog().setTitle("Delivery unconfirmed")
                    .setMessage("Check the room for this message before sending it again.")
                    .setNegativeButton("Close", null)
                    .setPositiveButton("Copy", (dialog, which) -> copyPendingMessage(message)).show();
            };
            state.setOnClickListener(retry);
            bubble.setOnClickListener(retry);
            bubble.setOnLongClickListener(view -> {
                copyPendingMessage(message);
                return true;
            });
        }
        footer.addView(state);
        bubble.addView(footer);
        return bubble;
    }

    private void copyPendingMessage(PendingMessage message) {
        copyText("Message", "gif".equals(message.kind) ? message.gifUrl : message.text);
    }

    private void replacePendingBubble(PendingMessage message) {
        View previous = pendingViews.remove(message);
        if (previous != null) {
            int index = messages.indexOfChild(previous);
            if (index >= 0) {
                messages.removeViewAt(index);
                View replacement = pendingBubble(message);
                pendingViews.put(message, replacement);
                placeMessageView(replacement, index);
                return;
            }
        }
        appendPendingMessages();
    }

    private void submitPendingMessage(PendingMessage message) {
        if (roomId == null || pendingRoomKey == null || sending || message.inFlight) return;
        String code = roomId, key = roomAdminKey, roomKey = pendingRoomKey;
        boolean receiptSupported = supportsSendRetry;
        message.inFlight = true;
        sending = true;
        sendButton.setEnabled(false);
        replacePendingBubble(message);
        JSONObject body = json("text", message.text, "kind", message.kind, "gifUrl", message.gifUrl,
            "replyToId", message.replyToId, "clientSendId", message.id);
        requests.execute(() -> {
            try {
                JSONObject response = api.request("POST", "rooms/" + code + "/messages", body, key);
                if (!response.optBoolean("ok")) throw new IllegalStateException("Unexpected send response.");
                main.post(() -> finishPendingMessage(roomKey, message, response, null));
            } catch (Exception error) {
                main.post(() -> {
                    message.safeToRetry = receiptSupported || error instanceof HuskyApi.ApiException apiError
                        && apiError.status >= 400 && apiError.status < 500;
                    finishPendingMessage(roomKey, message, null, error);
                });
            }
        });
    }

    private void finishPendingMessage(String roomKey, PendingMessage message, JSONObject response, Exception error) {
        if (destroyed) return;
        message.inFlight = false;
        List<PendingMessage> pending = pendingMessages.get(roomKey);
        if (pending == null || !pending.contains(message)) return;
        if (error == null) {
            pending.remove(message);
            if (pending.isEmpty()) pendingMessages.remove(roomKey);
        }
        if (!roomKey.equals(pendingRoomKey)) return;
        sending = false;
        sendButton.setEnabled(composer.isEnabled());
        if (error != null) {
            replacePendingBubble(message);
            showErrorToast(error);
            return;
        }
        View pendingView = pendingViews.remove(message);
        if (pendingView != null) messages.removeView(pendingView);
        messageMutationVersion++;
        if (!appUnlocked) return;
        JSONObject confirmed = response.optJSONObject("message");
        JSONArray items = currentThread == null ? null : currentThread.optJSONArray("messages");
        if (response.optBoolean("replayed") || confirmed == null || items == null) {
            refreshChat();
            return;
        }
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && item.optLong("id") == confirmed.optLong("id")) return;
        }
        items.put(confirmed);
        displayThread(currentThread);
    }

    private void showSettings() {
        openScreen("Settings", signedInAccount ? "@" + username + " · Permanent username" : "Guest mode",
            this::populateSettings);
    }

    private void populateSettings(LinearLayout settings) {
        settings.removeAllViews();
        LinearLayout profileRow = row();
        profileRow.setPadding(dp(4), dp(4), dp(4), dp(14));
        TextView avatar = new TextView(this);
        String initial = !userAvatar.isEmpty() ? userAvatar
            : (signedInAccount && !username.isEmpty() ? username.substring(0, 1).toUpperCase(Locale.ROOT)
            : ACCOUNT_AVATARS[Math.abs(accountKey().hashCode() % DEFAULT_AVATAR_COUNT)]);
        avatar.setText(initial);
        avatar.setTextSize(22);
        avatar.setTypeface(Typeface.DEFAULT_BOLD);
        avatar.setTextColor(WHITE);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(shape(AVATAR_COLORS[Math.abs(accountKey().hashCode()) % AVATAR_COLORS.length], 26));
        avatar.setOnClickListener(v -> showAvatarPicker());
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(dp(52), dp(52));
        avLp.rightMargin = dp(14);
        profileRow.addView(avatar, avLp);
        LinearLayout pInfo = column();
        pInfo.addView(label(signedInAccount ? "@" + username : "Guest", 18, cInk(), true));
        pInfo.addView(label("Tap logo to change · " + (signedInAccount ? "Signed in" : "Guest mode"), 13, cMuted()));
        profileRow.addView(pInfo, new LinearLayout.LayoutParams(0, -2, 1));
        settings.addView(profileRow);

        View divTop = new View(this);
        divTop.setBackgroundColor(cDivider());
        settings.addView(divTop, new LinearLayout.LayoutParams(-1, dp(1)));

        settings.addView(settingsRow("👤", "Account",
            signedInAccount ? "Signed in as @" + username + " · Tap to manage" : "Sign in or create an account",
            this::showAccountScreen));

        String lockSub = isAppLockEnabled()
            ? (isBiometricEnabled() ? "4-digit PIN + Fingerprint enabled" : "4-digit PIN enabled (phone only)")
            : "Set a 4-digit PIN or Fingerprint lock";
        settings.addView(settingsRow("🔒", "App Lock & Privacy", lockSub, this::showAppLockAndPrivacyScreen));

        String themeMode = getPreferences(MODE_PRIVATE).getString("theme_mode", "dark");
        String themeLabel = "light".equals(themeMode) ? "Light" : ("system".equals(themeMode) ? "Follow system" : "Dark");
        settings.addView(settingsRow("🎨", "Theme",
            "Current: " + themeLabel + " (Dark, Light, System)",
            this::showThemeScreen));

        boolean notifOn = getPreferences(MODE_PRIVATE).getBoolean("notif_enabled", true);
        settings.addView(settingsRow("🔔", "Notifications",
            (notifOn ? "Message alerts on" : "Message alerts muted") + " · Tap to change sound",
            this::showNotificationsScreen));

        settings.addView(settingsRow("❔", "Help & FAQ",
            "Room expiry, invites and support",
            this::showHelpFaq));

        settings.addView(settingsRow("🔄", "Updates",
            "Current v" + BuildConfig.VERSION_NAME + (BuildConfig.PLAY_BUILD ? " · Google Play" : " · Check GitHub releases"),
            () -> checkForUpdates(false)));

        settings.addView(settingsRow("🌐", "Open in browser",
            "Launch Husky web chat in your browser",
            () -> openInBrowser(api.host() + "/")));

        settings.addView(settingsRow("ℹ️", "About Husky",
            "Version " + BuildConfig.VERSION_NAME + " · Temporary private chats",
            null));
        if (!roomTimingLog.isEmpty()) settings.addView(waButton("Copy room timings", false,
            () -> copyText("Room timings", String.join("\n", roomTimingLog))));

        settings.addView(space(14));
        settings.addView(waButton("Back to chats", true, this::navigateBack));
    }

    private void showTutorial() {
        LinearLayout page = openScreen("Tutorial", "");
        showTutorialStep(page, 0);
    }

    private void showTutorialStep(LinearLayout page, int step) {
        String[][] steps = {
            {"Create or join a room", "Tap + on the Rooms screen to start a conversation. Choose how long it lasts, from one minute to 30 days.",
             "Have an invitation? Open the link or tap Join and enter the six-character room code."},
            {"Invite your group", "Open the room’s ⋮ menu and choose Share invite. Send the link only to people you want in the room.",
             "Keep the admin key private. For a password-protected room, share the member password instead."},
            {"Format a message", "Press and hold a word in the practice box. Drag the handles to select text, then choose Bold or Italic. Look under ⋮ for more actions.",
             "Try it here. Nothing you type is sent to a room."},
            {"Reply, react and search", "Swipe a message to the right to reply. Tap a message to react, or hold it and choose Select to copy part of the text.",
             "Web search sends the selected words to Google. To find a message in this room, use ⋮ and Search messages."},
            {"Check unread messages", "A green time and number show unread messages on this device. Open the room to clear the count.",
             "Hold a room in the list to pin, archive or mute it. Muting silences alerts and keeps the unread count."},
            {"Manage a room", "Owners can open Room settings to show when people join or leave. Both notices start off. Admins can edit rules and extend the timer before it expires.",
             "Open People here to manage members. If you edit your username, earlier messages keep the name you used when you sent them."},
            {"Protect your privacy", "Use Settings to set a PIN and choose whether notifications show message previews.",
             "Room expiry ends access in Husky. Other people may have saved copies. You can revisit this tour in Help & FAQ."}
        };
        hideKeyboard();
        page.removeAllViews();
        TextView progress = label("Step " + (step + 1) + " of " + steps.length, 14, cAccent(), true);
        progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(progress);
        LinearLayout track = row();
        for (int index = 0; index < steps.length; index++) {
            View segment = new View(this);
            segment.setBackground(shape(index <= step ? cAccent() : cDivider(), 3));
            LinearLayout.LayoutParams bar = new LinearLayout.LayoutParams(0, dp(5), 1);
            bar.setMarginEnd(dp(4));
            track.addView(segment, bar);
        }
        page.addView(space(8));
        page.addView(track);
        page.addView(space(24));
        TextView title = label(steps[step][0], 24, cInk(), true);
        title.setAccessibilityHeading(true);
        page.addView(title);
        page.addView(space(12));
        page.addView(label(steps[step][1], 17, cInk()));
        page.addView(space(16));
        LinearLayout example = column();
        example.setPadding(dp(16), dp(14), dp(16), dp(14));
        example.setBackground(shape(cCard(), 16));
        example.addView(label(steps[step][2], 15, cMuted()));
        if (step == 2) {
            EditText practice = field("Practice message", InputType.TYPE_CLASS_TEXT, 255);
            practice.setText("Meet us at noon");
            ChatText.selection(this, practice);
            example.addView(practice);
            TextView preview = label("", 17, cInk());
            preview.setPadding(0, dp(12), 0, 0);
            preview.setText(ChatText.render(practice.getText().toString()));
            practice.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
                public void onTextChanged(CharSequence text, int start, int before, int count) {
                    preview.setText(ChatText.render(text.toString()));
                }
                public void afterTextChanged(Editable text) {}
            });
            example.addView(preview);
        }
        page.addView(example);
        page.addView(space(24));
        LinearLayout actions = row();
        if (step > 0) {
            actions.addView(waButton("Back", false, () -> showTutorialStep(page, step - 1)),
                new LinearLayout.LayoutParams(0, -2, 1));
            actions.addView(new View(this), new LinearLayout.LayoutParams(dp(8), 1));
        }
        boolean last = step == steps.length - 1;
        actions.addView(waButton(last ? "Finish" : "Next", true, () -> {
            if (last) navigateBack();
            else showTutorialStep(page, step + 1);
        }), new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(actions);
        if (!last) page.addView(waButton("Skip", false, this::navigateBack));
        page.post(() -> {
            if (page.getParent() instanceof ScrollView scroll) scroll.scrollTo(0, 0);
            if (title.isAttachedToWindow()) title.announceForAccessibility(progress.getText() + ". " + title.getText());
        });
    }

    private CheckBox noticeOption(String title, boolean enabled) {
        CheckBox option = new CheckBox(this);
        option.setText(title);
        option.setTextColor(cInk());
        option.setMinHeight(dp(48));
        option.setChecked(enabled);
        return option;
    }

    private void showHelpFaq() {
        LinearLayout content = openScreen("Help & FAQ", "");
        content.addView(waButton("Tutorial", false, this::showTutorial));
        content.addView(space(16));

        addFaq(content, "How do I create or join a room?",
            "Tap + on the Rooms screen to create a room. Tap Join to enter a room code, or open a Husky invite link.");
        addFaq(content, "How long does a room last?",
            "Choose an expiry from 1 minute to 30 days. Android starts with 24 hours. The same limits apply when you are signed in.");
        addFaq(content, "Can I extend a room?",
            "A room admin can open Room settings before the room expires and reset the timer to up to 30 days from when they save.");
        addFaq(content, "How do I invite someone?",
            "Open the room menu and choose Share invite.");
        addFaq(content, "How do I mute a room?",
            "Touch and hold the room in the room list, then choose Mute notifications.");

        content.addView(waButton("Email support", true, () -> openSupportEmail("Husky support request", "")));
    }

    private void addFaq(LinearLayout content, String question, String answer) {
        TextView heading = label(question, 16, cInk(), true);
        heading.setAccessibilityHeading(true);
        content.addView(heading);
        TextView body = label(answer, 14, cMuted());
        body.setPadding(0, dp(4), 0, dp(14));
        content.addView(body);
    }

    private LinearLayout settingsRow(String icon, String title, String subtitle, Runnable onClick) {
        LinearLayout item = row();
        item.setPadding(dp(4), dp(14), dp(4), dp(14));
        TextView ic = label(icon, 20, cMuted());
        ic.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(40), -2);
        icLp.rightMargin = dp(10);
        item.addView(ic, icLp);
        LinearLayout textCol = column();
        textCol.addView(label(title, 16, cInk(), true));
        textCol.addView(label(subtitle, 13, cMuted()));
        item.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));
        if (onClick != null) item.setOnClickListener(v -> onClick.run());
        return item;
    }

    private void showAvatarPicker() {
        LinearLayout options = openScreen("Choose Husky logo", "");

        int columns = 4;
        for (int start = 0; start < ACCOUNT_AVATARS.length; start += columns) {
            LinearLayout choices = row();
            options.addView(choices);
            for (int i = start; i < Math.min(start + columns, ACCOUNT_AVATARS.length); i++) {
                String chosen = ACCOUNT_AVATARS[i];
                boolean selected = chosen.equals(userAvatar);
                TextView tile = label(chosen, 27, cInk());
                tile.setGravity(Gravity.CENTER);
                tile.setSelected(selected);
                tile.setBackground(shape(selected ? cNavPill() : cHomeSearch(), 16));
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(54), 1);
                size.setMargins(dp(4), dp(4), dp(4), dp(4));
                choices.addView(tile, size);
                tile.setOnClickListener(v -> {
                    if (busy) return;
                    if (signedInAccount) {
                        runSilent(() -> api.request("POST", "account/profile", json("avatar", chosen)),
                            res -> applyAvatarChoice(chosen), this::showErrorToast);
                    } else {
                        applyAvatarChoice(chosen);
                    }
                });
            }
        }
    }

    private void applyAvatarChoice(String chosen) {
        userAvatar = chosen;
        toast("Logo updated.");
        navigateBack();
    }

    private void showAccountScreen() {
        LinearLayout account = openScreen("Account", "");
        if (signedInAccount) {
            TextView signOutStatus = label("", 13, cDanger());
            signOutStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            signOutStatus.setVisibility(View.GONE);
            account.addView(signOutStatus);
            account.addView(label("Signed in as @" + username, 16, cInk(), true));
            account.addView(label("Your username is kept across devices.", 14, cMuted()));
            account.addView(space(12));
            account.addView(waButton("Sign out", false, () -> {
                if (busy) return;
                status = signOutStatus;
                signOut();
            }));
        } else {
            account.addView(label("Sign in to keep your username across devices, or create a new account.", 16, cInk()));
            account.addView(space(12));
            account.addView(waButton("Sign up", true, () -> showAuth(true, null)));
            account.addView(waButton("Sign in", false, () -> showAuth(false, null)));
            account.addView(waButton("Sign in with Google", false, this::googleSignIn));
        }
    }

    private void showThemeScreen() {
        String current = getPreferences(MODE_PRIVATE).getString("theme_mode", "dark");
        int checked = "light".equals(current) ? 1 : ("system".equals(current) ? 2 : 0);
        String[] options = {"Dark", "Light", "Follow system"};
        String[] values = {"dark", "light", "system"};
        LinearLayout box = openScreen("App theme", "");
        addRadioOptions(box, options, checked, which -> {
            getPreferences(MODE_PRIVATE).edit().putString("theme_mode", values[which]).apply();
            toast("Theme set to " + options[which]);
            showRooms();
            if (roomsVisible) showSettings();
        });
    }

    private void addRadioOptions(LinearLayout box, String[] options, int checked, Consumer<Integer> select) {
        RadioGroup group = new RadioGroup(this);
        for (int i = 0; i < options.length; i++) {
            int index = i;
            RadioButton option = new RadioButton(this);
            option.setId(View.generateViewId());
            option.setMinHeight(dp(48));
            option.setText(options[i]);
            option.setTextColor(cInk());
            option.setButtonTintList(ColorStateList.valueOf(cAccent()));
            group.addView(option);
            if (i == checked) group.check(option.getId());
            option.setOnClickListener(v -> select.accept(index));
        }
        box.addView(group);
    }

    private void ensureNotificationPermission(boolean force) {
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        if (!force && getPreferences(MODE_PRIVATE).getBoolean("notif_perm_asked", false)) return;
        getPreferences(MODE_PRIVATE).edit().putBoolean("notif_perm_asked", true).apply();
        requestPermissions(new String[] {android.Manifest.permission.POST_NOTIFICATIONS}, 902);
    }

    private void showNotificationsScreen() {
        ensureNotificationPermission(true);
        openScreen("Notifications", "", this::populateNotifications);
    }

    private void populateNotifications(LinearLayout box) {
        box.removeAllViews();
        CheckBox notifToggle = new CheckBox(this);
        notifToggle.setButtonTintList(ColorStateList.valueOf(cAccent()));
        notifToggle.setText("Message notification alerts");
        notifToggle.setTextColor(cInk());
        notifToggle.setChecked(getPreferences(MODE_PRIVATE).getBoolean("notif_enabled", true));
        notifToggle.setOnCheckedChangeListener((btn, checked) -> {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notif_enabled", checked).apply();
            HuskyPush.sync(this,api);
            toast(checked ? "Message notifications enabled." : "Message notifications muted.");
        });
        box.addView(notifToggle);
        box.addView(waButton("Vibration · " + HuskyNotifications.vibrationMode(this).label, false,
            this::showVibrationScreen));
        CheckBox previews = new CheckBox(this);
        previews.setButtonTintList(ColorStateList.valueOf(cAccent()));
        previews.setText("Show message previews");previews.setTextColor(cInk());
        previews.setChecked(getPreferences(MODE_PRIVATE).getBoolean("notif_preview",true));
        previews.setOnCheckedChangeListener((button,on)->{
            getPreferences(MODE_PRIVATE).edit().putBoolean("notif_preview",on).apply();
            NotificationManager manager=getSystemService(NotificationManager.class);if(manager!=null)manager.cancelAll();
        });
        box.addView(previews);
        box.addView(label("Locked rooms always hide message text. Long-press a room for mute and mention settings.",13,cMuted()));
        box.addView(space(8));
        box.addView(waButton("Select notification sound", false, this::pickNotificationSound));
        box.addView(waButton("Android notification settings", false, this::openNotificationSettings));
        box.addView(waButton("Send test notification", true, () -> {
            NotificationManager manager = getSystemService(NotificationManager.class);
            String channel = ensureMessageChannel();
            if (manager == null || !manager.areNotificationsEnabled()
                || manager.getNotificationChannel(channel).getImportance() == NotificationManager.IMPORTANCE_NONE) {
                toast("Notifications are blocked. Enable them in Android notification settings.");
                openNotificationSettings();
                return;
            }
            if (!getPreferences(MODE_PRIVATE).getBoolean("notif_enabled", true)) {
                toast("Enable message notification alerts first.");
                return;
            }
            postSystemNotification("Husky notification test", "Message previews and the selected sound are ready to test.");
            toast("Test sent. Check your notification shade.");
        }));
    }

    private void showVibrationScreen() {
        LinearLayout box = openScreen("Notification vibration", "");
        HuskyNotifications.VibrationMode[] modes = HuskyNotifications.VibrationMode.values();
        String[] options = new String[modes.length];
        for (int i = 0; i < modes.length; i++) options[i] = modes[i].label;
        addRadioOptions(box, options, HuskyNotifications.vibrationMode(this).ordinal(), which -> {
            HuskyNotifications.setVibrationMode(this, modes[which]);
            navigateBack();
        });
    }

    private void showAppLockAndPrivacyScreen() {
        openScreen("App Lock & Privacy", "", this::populateAppLock);
    }

    private void populateAppLock(LinearLayout box) {
        box.removeAllViews();
        boolean enabled = isAppLockEnabled();
        box.addView(waButton(enabled ? "Change 4-digit PIN" : "Enable 4-digit PIN lock", true,
            this::showAppLockSetupScreen));
        box.addView(space(8));
        CheckBox bioToggle = new CheckBox(this);
        bioToggle.setText("Unlock with Fingerprint / Biometrics");
        bioToggle.setTextColor(enabled ? cInk() : cMuted());
        bioToggle.setButtonTintList(ColorStateList.valueOf(enabled ? cAccent() : cMuted()));
        bioToggle.setEnabled(enabled);
        bioToggle.setChecked(enabled && isBiometricEnabled());
        bioToggle.setOnCheckedChangeListener((button, checked) -> {
            getPreferences(MODE_PRIVATE).edit().putBoolean("applock_biometric", checked).apply();
            toast(checked ? "Fingerprint unlock enabled." : "Fingerprint unlock disabled.");
        });
        box.addView(bioToggle);
        if (!enabled) {
            box.addView(label("Set a PIN to enable fingerprint unlock.", 14, cMuted()));
        } else {
            box.addView(space(8));
            box.addView(waButton("Disable App Lock", false, () -> {
                getPreferences(MODE_PRIVATE).edit()
                    .remove("applock_pin_hash").remove("applock_pin_salt").remove("applock_biometric").apply();
                toast("App Lock disabled.");
                populateAppLock(box);
            }));
        }
        box.addView(space(8));
        box.addView(waButton("Privacy & safety policies", false, this::showPolicyMenu));
    }

    private void showAppLockSetupScreen() {
        LinearLayout box = openScreen("Set 4-digit App Lock PIN", "");
        box.addView(label("Enter a 4-digit PIN (stored only on this phone)", 14, cMuted()));
        EditText[] pin = createPinBoxes(box);
        box.addView(space(10));
        box.addView(label("Confirm 4-digit PIN", 14, cMuted()));
        EditText[] confirmation = createPinBoxes(box);
        Runnable savePin = () -> {
            String first = readPinBoxes(pin);
            String second = readPinBoxes(confirmation);
            if (first.length() != 4 || second.length() != 4) {
                toast("Enter all four digits in both rows.");
                focusFirstEmptyPinBox(first.length() != 4 ? pin : confirmation);
                return;
            }
            if (!first.equals(second)) {
                toast("PINs do not match.");
                for (EditText digit : confirmation) digit.setText("");
                confirmation[0].requestFocus();
                return;
            }
            byte[] saltBytes = new byte[16];
            new SecureRandom().nextBytes(saltBytes);
            String salt = bytesToHex(saltBytes);
            String hash = sha256Hex(salt + ":" + first);
            getPreferences(MODE_PRIVATE).edit()
                .putString("applock_pin_salt", salt)
                .putString("applock_pin_hash", hash)
                .apply();
            toast("4-digit App Lock enabled.");
            navigateBack();
        };
        setPinEditorAction(pin[3], EditorInfo.IME_ACTION_NEXT, () -> {
            if (readPinBoxes(pin).length() == 4) confirmation[0].requestFocus();
            else focusFirstEmptyPinBox(pin);
        });
        setPinEditorAction(confirmation[3], EditorInfo.IME_ACTION_DONE, savePin);
        box.addView(waButton("Save PIN", true, savePin));
        pin[0].requestFocus();
    }

    private void setPinEditorAction(EditText digit, int action, Runnable onEnter) {
        digit.setImeOptions(action);
        digit.setOnEditorActionListener((view, actionId, event) -> {
            if (event == null && actionId != action) return false;
            if (event != null && event.getKeyCode() != KeyEvent.KEYCODE_ENTER
                    && event.getKeyCode() != KeyEvent.KEYCODE_NUMPAD_ENTER) return false;
            if (event == null || event.getAction() == KeyEvent.ACTION_UP) onEnter.run();
            return true;
        });
    }

    private static void focusFirstEmptyPinBox(EditText[] digits) {
        for (EditText digit : digits) {
            if (digit.length() == 0) {
                digit.requestFocus();
                return;
            }
        }
    }

    private EditText[] createPinBoxes(LinearLayout parent) {
        LinearLayout row = row();
        row.setGravity(Gravity.CENTER_HORIZONTAL);
        row.setPadding(0, dp(6), 0, dp(4));
        EditText[] boxes = new EditText[4];
        for (int i = 0; i < 4; i++) {
            EditText et = new EditText(this);
            et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
            et.setFilters(new InputFilter[] {new InputFilter.LengthFilter(1)});
            et.setMaxLines(1);
            et.setGravity(Gravity.CENTER);
            et.setTextSize(20);
            et.setTypeface(Typeface.DEFAULT_BOLD);
            et.setTextColor(WHITE);
            et.setBackground(shape(WA_TEAL_DARK, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(54));
            lp.setMargins(dp(5), 0, dp(5), 0);
            et.setLayoutParams(lp);
            boxes[i] = et;
            row.addView(et);
        }
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            if (idx < 3) setPinEditorAction(boxes[i], EditorInfo.IME_ACTION_NEXT, () -> {
                if (boxes[idx].length() > 0) boxes[idx + 1].requestFocus();
            });
            boxes[i].addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    if (s != null && s.length() == 1 && idx < 3) boxes[idx + 1].requestFocus();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
        }
        parent.addView(row);
        return boxes;
    }

    private static String readPinBoxes(EditText[] boxes) {
        StringBuilder sb = new StringBuilder(4);
        for (EditText b : boxes) sb.append(b.getText().toString().trim());
        return sb.toString();
    }

    private boolean isAppLockEnabled() {
        return !getPreferences(MODE_PRIVATE).getString("applock_pin_hash", "").isEmpty();
    }

    private boolean isBiometricEnabled() {
        return getPreferences(MODE_PRIVATE).getBoolean("applock_biometric", false);
    }

    private void showAppLockScreen(Runnable onUnlocked) {
        simpleScreen("Husky Locked", "Enter your 4-digit PIN");
        LinearLayout card = column();
        card.setBackground(shape(cCard(), 16));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(label("🔒  App Lock", 18, cInk(), true));
        card.addView(label("PIN is stored only on this phone.", 13, cMuted()));
        EditText[] pinBoxes = createPinBoxes(card);

        Runnable tryPin = () -> {
            var prefs = getPreferences(MODE_PRIVATE);
            String salt = prefs.getString("applock_pin_salt", "");
            String expected = prefs.getString("applock_pin_hash", "");
            String actual = sha256Hex(salt + ":" + readPinBoxes(pinBoxes));
            if (!expected.isEmpty() && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8))) {
                onUnlocked.run();
            } else {
                status.setVisibility(View.VISIBLE);
                status.setText("Incorrect PIN.");
                for (EditText b : pinBoxes) b.setText("");
                pinBoxes[0].requestFocus();
            }
        };

        setPinEditorAction(pinBoxes[3], EditorInfo.IME_ACTION_DONE, () -> {
            if (readPinBoxes(pinBoxes).length() == 4) tryPin.run();
            else focusFirstEmptyPinBox(pinBoxes);
        });
        pinBoxes[3].addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (s != null && s.length() == 1 && readPinBoxes(pinBoxes).length() == 4) tryPin.run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        card.addView(space(12));
        card.addView(waButton("Unlock", true, tryPin));
        if (isBiometricEnabled()) {
            card.addView(space(8));
            card.addView(waButton("Use Fingerprint", false, () -> triggerBiometricUnlock(onUnlocked)));
            main.post(() -> triggerBiometricUnlock(onUnlocked));
        }
        root.addView(card);
        pinBoxes[0].requestFocus();
    }

    private void triggerBiometricUnlock(Runnable onUnlocked) {
        try {
            BiometricPrompt prompt = new BiometricPrompt.Builder(this)
                .setTitle("Unlock Husky")
                .setSubtitle("Use your fingerprint to unlock")
                .setNegativeButton("Use PIN", getMainExecutor(), (d, w) -> {})
                .build();
            prompt.authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    main.post(onUnlocked);
                }
            });
        } catch (Exception ignored) {}
    }

    private String ensureMessageChannel() { return HuskyNotifications.ensureMessageChannel(this); }
    private AudioAttributes notificationAudioAttributes() { return HuskyNotifications.notificationAudioAttributes(); }
    private void openNotificationSettings() {
        String channel = ensureMessageChannel();
        try {
            startActivity(new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
                .putExtra(Settings.EXTRA_CHANNEL_ID, channel));
        } catch (ActivityNotFoundException unavailable) {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }


    private void postSystemNotification(String title, String body) {
        HuskyNotifications.postSystemNotification(this, title, body, roomId==null?"test":roomId+":poll");
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return bytesToHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return "";
        }
    }

    private static String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.ROOT, "%02x", b));
        return sb.toString();
    }

    private void openInBrowser(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            toast("No browser available.");
        }
    }

    private void pickNotificationSound() {
        String saved = getPreferences(MODE_PRIVATE).getString("notif_sound_uri", null);
        Uri current = saved == null
            ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            : (saved.isEmpty() ? null : Uri.parse(saved));
        Intent intent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select notification sound")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, current);
        try {
            startActivityForResult(intent, REQ_RINGTONE);
        } catch (ActivityNotFoundException e) {
            toast("No sound picker available on this device.");
        }
    }

    private void playNotificationSound() {
        if (!getPreferences(MODE_PRIVATE).getBoolean("notif_enabled", true)) return;
        try {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager == null || !manager.areNotificationsEnabled()) return;
            NotificationChannel channel = manager.getNotificationChannel(ensureMessageChannel());
            if (channel == null || channel.getImportance() < NotificationManager.IMPORTANCE_DEFAULT) return;
            Uri uri = channel.getSound();
            if (uri == null) return;
            if (foregroundAlert != null) foregroundAlert.stop();
            foregroundAlert = RingtoneManager.getRingtone(this, uri);
            if (foregroundAlert != null) {
                foregroundAlert.setAudioAttributes(notificationAudioAttributes());
                foregroundAlert.play();
            }
        } catch (Exception error) {
            android.util.Log.w("HuskyNotifications", "Could not play message sound", error);
        }
    }

    private void signOut() {
        run(() -> {
            JSONObject response = api.request("POST", "account/logout", json());
            HuskyPush.clear(this, api);
            api.forgetSession();
            return response;
        }, data -> {
            username = "";
            userAvatar = "";
            signedInAccount = false;
            toast("Signed out.");
            showRooms();
        }, this::showError);
    }

    private void showPolicyMenu() {
        openScreen("Privacy and safety", "", this::populatePolicyMenu);
    }

    private void populatePolicyMenu(LinearLayout links) {
        links.removeAllViews();
        for (PolicyDocuments.Page page : PolicyDocuments.Page.values()) {
            links.addView(waButton(page.label, false, () -> showPolicy(page)));
            links.addView(space(6));
        }
        if (!blockedSenders().isEmpty()) {
            links.addView(waButton("Clear blocked senders on this phone", false, () ->
                roomAwareDialog().setTitle("Unblock all senders?")
                    .setMessage("Their messages can appear in chat again on this phone.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Unblock all", (dialog, which) -> {
                        getPreferences(MODE_PRIVATE).edit().remove("blocked:" + accountKey()).apply();
                        populatePolicyMenu(links);
                        toast("Blocked sender list cleared.");
                    }).show()));
        }
    }

    private void showPolicy(PolicyDocuments.Page page) {
        LinearLayout box = openScreen(page.label, "");
        TextView text = label("", 16, cInk());
        box.addView(text);
        try {
            var content = new SpannableStringBuilder(policies.body(page));
            for (URLSpan link : content.getSpans(0, content.length(), URLSpan.class)) {
                content.setSpan(new ClickableSpan() {
                    @Override public void onClick(View view) {
                        openPolicyLink(link.getURL());
                    }
                }, content.getSpanStart(link), content.getSpanEnd(link), content.getSpanFlags(link));
                content.removeSpan(link);
            }
            text.setText(content);
            text.setMovementMethod(LinkMovementMethod.getInstance());
        } catch (java.io.IOException error) {
            text.setText("This policy could not be opened. Contact " + policies.supportEmail() + " for a copy.");
        }
        box.addView(space(12));
        box.addView(waButton(page == PolicyDocuments.Page.DELETION ? "Email deletion request" : "Email support", true, () -> {
            String details = page == PolicyDocuments.Page.DELETION && !username.trim().isEmpty()
                ? "Husky username: @" + username + "\n\nPlease delete my Husky account and associated data."
                : "";
            openSupportEmail(page.emailSubject, details);
        }));
    }

    private void openPolicyLink(String target) {
        for (PolicyDocuments.Page page : PolicyDocuments.Page.values()) {
            if (page.asset.equals(target)) {
                showPolicy(page);
                return;
            }
        }
        Uri link = Uri.parse(target);
        if (!"https".equalsIgnoreCase(link.getScheme())) return;
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, link));
        } catch (ActivityNotFoundException error) {
            roomAwareDialog().setTitle("Open in a browser").setMessage(target)
                .setPositiveButton("Close", null).show();
        }
    }

    private void openSupportEmail(String subject, String details) {
        Uri email = Uri.parse("mailto:" + policies.supportEmail() + "?subject=" + Uri.encode(subject)
            + (details.isEmpty() ? "" : "&body=" + Uri.encode(details)));
        try {
            startActivity(new Intent(Intent.ACTION_SENDTO, email));
        } catch (ActivityNotFoundException error) {
            roomAwareDialog().setTitle(policies.supportName())
                .setMessage("Email " + policies.supportEmail() + ".\nSubject: " + subject)
                .setPositiveButton("Close", null).show();
        }
    }

    private static final boolean BETA_BUILD = BuildConfig.APPLICATION_ID.endsWith(".beta");

    private void checkForUpdates(boolean silent) {
        if (BuildConfig.PLAY_BUILD) {
            if (!silent) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                        "https://play.google.com/store/apps/details?id=" + getPackageName())));
                } catch (android.content.ActivityNotFoundException e) {
                    toast("Open Google Play to check for updates.");
                }
            }
            return;
        }
        if (silent && checkedUpdates) return;
        checkedUpdates = true;
        if (!silent) toast("Checking GitHub releases…");
        requests.execute(() -> {
            HttpsURLConnection conn = null;
            try {
                conn = (HttpsURLConnection) URI.create("https://api.github.com/repos/Chillbroz005/Husky_Chat_Room/releases" + (BETA_BUILD ? "?per_page=30" : "/latest"))
                    .toURL().openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "Husky-Android/" + BuildConfig.VERSION_NAME);
                int status = conn.getResponseCode();
                if (status != 200) {
                    if (!silent) main.post(() -> toast("No published GitHub release found yet."));
                    return;
                }
                var out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                try (InputStream in = conn.getInputStream()) {
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                }
                String response = new String(out.toByteArray(), StandardCharsets.UTF_8);
                JSONArray releases = BETA_BUILD ? new JSONArray(response) : new JSONArray().put(new JSONObject(response));
                int remoteCode = 0;
                String apkUrl = "", versionTag = "", notes = "";
                for (int i = 0; i < releases.length(); i++) {
                    JSONObject release = releases.getJSONObject(i);
                    String candidate = release.optString("tag_name");
                    int version = parseReleaseVersionCode(candidate);
                    JSONArray assets = release.optJSONArray("assets");
                    if (release.optBoolean("draft") || version <= remoteCode || assets == null) continue;
                    for (int j = 0; j < assets.length(); j++) {
                        JSONObject asset = assets.getJSONObject(j);
                        if (!asset.optString("name").endsWith(BETA_BUILD ? "-beta.apk" : ".apk")) continue;
                        apkUrl = asset.optString("browser_download_url");
                        versionTag = candidate;
                        remoteCode = version;
                        notes = release.optString("body").trim();
                        break;
                    }
                }
                final String tag = versionTag, finalUrl = apkUrl;
                final String highlights = notes.isEmpty() ? "" : "\n\n" + notes;
                final int finalCode = remoteCode;
                main.post(() -> {
                    if (destroyed) return;
                    if (finalCode > BuildConfig.VERSION_CODE && !finalUrl.isEmpty()) {
                        var prefs = getPreferences(MODE_PRIVATE);
                        int seenCode = prefs.getInt("update_seen_code", 0);
                        long seenAt = prefs.getLong("update_seen_at", 0L);
                        if (seenCode != finalCode || seenAt <= 0L) {
                            seenAt = System.currentTimeMillis();
                            prefs.edit().putInt("update_seen_code", finalCode).putLong("update_seen_at", seenAt).apply();
                        }
                        long daysElapsed = (System.currentTimeMillis() - seenAt) / 86400000L;
                        boolean force = daysElapsed >= 7;
                        AlertDialog.Builder b = roomAwareDialog()
                            .setTitle(force ? "Update required (" + tag + ")" : "Update available (" + tag + ")")
                            .setMessage((force
                                ? "This version of Husky is over 7 days behind. Please update now to continue."
                                : "A newer version of Husky is ready (current v" + BuildConfig.VERSION_NAME + "). Update within " + Math.max(1, 7 - daysElapsed) + " day(s).") + highlights)
                            .setCancelable(!force)
                            .setPositiveButton("Update now", (d, w) -> downloadAndInstallApk(finalUrl, force));
                        if (!force) b.setNegativeButton("Later", null);
                        b.show();
                    } else if (!silent) {
                        toast("Husky is up to date (v" + BuildConfig.VERSION_NAME + ").");
                    }
                });
            } catch (Exception ignored) {
                if (!silent) main.post(() -> toast("Could not check for updates right now."));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private void downloadAndInstallApk(String apkUrl, boolean force) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            toast("Allow Husky to install updates, then tap Update now.");
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + getPackageName())));
            return;
        }
        AlertDialog progress = roomAwareDialog()
            .setTitle("Downloading update…")
            .setMessage("Please wait while Husky downloads the latest version.")
            .setCancelable(false)
            .create();
        progress.show();
        requests.execute(() -> {
            HttpsURLConnection conn = null;
            try {
                String currentUrl = apkUrl;
                for (int hops = 0; hops < 5; hops++) {
                    conn = (HttpsURLConnection) URI.create(currentUrl).toURL().openConnection();
                    conn.setConnectTimeout(15000);
                    conn.setReadTimeout(30000);
                    conn.setInstanceFollowRedirects(false);
                    int code = conn.getResponseCode();
                    if (code >= 300 && code < 400) {
                        String next = conn.getHeaderField("Location");
                        conn.disconnect();
                        if (next == null || next.isEmpty()) break;
                        currentUrl = next;
                        continue;
                    }
                    break;
                }
                if (conn == null || conn.getResponseCode() != 200) throw new Exception("Download failed.");
                File outFile = new File(getCacheDir(), "update.apk");
                long totalBytes = conn.getContentLengthLong();
                try (InputStream in = conn.getInputStream(); FileOutputStream fos = new FileOutputStream(outFile)) {
                    byte[] buf = new byte[8192];
                    int n;
                    long downloaded = 0;
                    int lastPercent = -1;
                    while ((n = in.read(buf)) != -1) {
                        fos.write(buf, 0, n);
                        downloaded += n;
                        if (totalBytes <= 0) continue;
                        int percent = Math.min(100, (int) (downloaded * 100.0 / totalBytes));
                        if (percent == lastPercent) continue;
                        lastPercent = percent;
                        main.post(() -> {
                            if (progress.isShowing()) {
                                progress.setMessage(String.format(Locale.getDefault(), "%d%% downloaded", percent));
                            }
                        });
                    }
                }
                main.post(() -> {
                    progress.dismiss();
                    Uri contentUri = Uri.parse("content://" + ApkFileProvider.AUTHORITY + "/update.apk");
                    Intent install = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(contentUri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(install);
                });
            } catch (Exception e) {
                main.post(() -> {
                    progress.dismiss();
                    toast("Update download failed. Please try again.");
                    if (force) checkForUpdates(false);
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static int parseReleaseVersionCode(String tag) {
        if (tag == null) return 0;
        Matcher m = Pattern.compile((BETA_BUILD ? "^husky-beta-v" : "^android-v") + "(\\d+)\\.(\\d+)\\.(\\d+)$").matcher(tag.trim());
        if (!m.matches()) return 0;
        try {
            int major = Integer.parseInt(m.group(1));
            int minor = Integer.parseInt(m.group(2));
            int patch = Integer.parseInt(m.group(3));
            return major * 1_000_000 + minor * 1_000 + patch;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // =========================================================================
    // UI HELPERS
    // =========================================================================
    private boolean screenshotsAllowed() {
        return roomId != null && roomId.equals(screenshotRoomId);
    }

    private static boolean isDeveloperSearch(String entry) {
        return entry.startsWith("dev:") || entry.startsWith("perf:");
    }

    private void reportRoomOpenTiming(String code, long joinMs, long firstDrawMs, int serverMs) {
        if (roomTimingKey == null || SystemClock.elapsedRealtime() >= roomTimingExpiresAt || roomTimingSamples >= 5) return;
        JSONObject sample = json("key", roomTimingKey, "room", code, "joinMs", joinMs, "firstDrawMs", firstDrawMs,
            "serverMs", serverMs);
        int sampleNumber = ++roomTimingSamples;
        long expiresAt = roomTimingExpiresAt;
        JSONObject local = json("joinMs", joinMs, "firstDrawMs", firstDrawMs, "androidAfterResponseMs", firstDrawMs - joinMs,
            "serverMs", serverMs < 0 ? JSONObject.NULL : serverMs);
        roomTimingLog.add(local.toString());
        if (sampleNumber == 5) roomTimingKey = null;
        requests.execute(() -> {
            try {
                JSONObject result = api.request("POST", "developer/room-timing", sample);
                Log.i("HuskyRoomTiming", result.toString());
                main.post(() -> {
                    if (destroyed || expiresAt != roomTimingExpiresAt) return;
                    roomTimingLog.set(sampleNumber - 1, result.toString());
                    if (sampleNumber == 5) toast("Room timing session complete.");
                });
            } catch (Exception error) {
                Log.i("HuskyRoomTiming", "Timing upload failed.");
                main.post(() -> toast("Could not upload room timing."));
            }
        });
    }

    private void verifyDeveloperCapture(String key, boolean measureRoomOpen) {
        if (key.isEmpty() || !visible || !roomsVisible || !appUnlocked) return;
        int screen = viewVersion;
        int attempt = ++developerCaptureAttempt;
        if (measureRoomOpen) roomTimingKey = null;
        else developerCaptureProfile = null;
        String profile = accountKey();
        requests.execute(() -> {
            try {
                boolean allowed = api.request("POST", "developer/capture", json("key", key))
                    .optBoolean("captureAllowed");
                main.post(() -> {
                    if (destroyed || attempt != developerCaptureAttempt || screen != viewVersion
                        || !visible || !roomsVisible || !profile.equals(accountKey())) return;
                    if (allowed && measureRoomOpen) {
                        roomTimingKey = key;
                        long sessionLengthMs = 15 * 60 * 1000L;
                        long expiresAt = SystemClock.elapsedRealtime() + sessionLengthMs;
                        roomTimingExpiresAt = expiresAt;
                        roomTimingSamples = 0;
                        roomTimingLog.clear();
                        main.postDelayed(() -> {
                            if (roomTimingExpiresAt == expiresAt) roomTimingKey = null;
                        }, sessionLengthMs);
                        toast("Room timing is on for the next five room opens.");
                    } else if (allowed) {
                        developerCaptureProfile = profile;
                        toast("Screenshots enabled for the next room until you leave it or background Husky.");
                    } else {
                        toast("Developer capture is unavailable.");
                    }
                });
            } catch (Exception error) {
                main.post(() -> {
                    if (destroyed || attempt != developerCaptureAttempt || screen != viewVersion
                        || !visible || !roomsVisible) return;
                    if (error instanceof HuskyApi.ApiException response) {
                        if (response.status == 403) toast("Invalid developer key.");
                        else if (response.status == 429) toast("Too many attempts. Try again in 15 minutes.");
                        else toast("Developer capture is unavailable.");
                    } else {
                        toast("Could not verify the developer key.");
                    }
                });
            }
        });
    }

    private void setChatCaptureProtected(boolean inRoom) {
        if (isEmulator()) return;
        if (inRoom && !screenshotsAllowed()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!inRoom);
    }

    private AlertDialog.Builder roomAwareDialog() {
        return roomAwareDialog(0);
    }

    private AlertDialog.Builder roomAwareDialog(int theme) {
        if (roomId == null || isEmulator()) return new AlertDialog.Builder(this, theme);
        return new AlertDialog.Builder(this, theme) {
            @Override public AlertDialog create() {
                AlertDialog dialog = super.create();
                dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                return dialog;
            }
        };
    }

    private void applyEdgeToEdgeInsets(View outer, View topBar, int padL, int padT, int padR, int padB) {
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setStatusBarColor(cBar());
        getWindow().setNavigationBarColor(cBg());
        topBar.setPadding(dp(padL), dp(padT), dp(padR), dp(padB));
        ViewCompat.setOnApplyWindowInsetsListener(outer, (view, insets) -> {
            var bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            var keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            topBar.setPadding(dp(padL), dp(padT) + bars.top, dp(padR), dp(padB));
            view.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, keyboard.bottom));
            return WindowInsetsCompat.CONSUMED;
        });
    }

    private void simpleScreen(String title, String detail) {
        simpleScreen(label(title, 22, WHITE, true), detail);
    }

    private void simpleScreen(View title, String detail) {
        roomsVisible=false;
        viewVersion++;
        screenBack = null;
        hideKeyboard();

        LinearLayout page = column();
        page.setBackgroundColor(cBg());

        LinearLayout header = column();
        header.setBackgroundColor(cBar());
        header.addView(title);
        if (!detail.isEmpty()) header.addView(label(detail, 13, cHeaderSub()));
        page.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root = column();
        root.setPadding(dp(16), dp(14), dp(16), dp(16));
        status = label("", 13, cDanger());
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        scroll.addView(root);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        applyEdgeToEdgeInsets(page, header, 18, 14, 18, 14);
        setBaseScreen(page);
        setChatCaptureProtected(roomId != null);
        page.requestApplyInsets();
    }

    private void setBaseScreen(View page) {
        if (closePeopleMenu != null) closePeopleMenu.run();
        finishScreenTransition();
        FrameLayout host = new FrameLayout(this);
        host.addView(page, new FrameLayout.LayoutParams(-1, -1));
        setContentView(host);
    }

    private LinearLayout openScreen(String title, String detail) {
        return openScreen(title, detail, null);
    }

    private LinearLayout openScreen(String title, String detail, Consumer<LinearLayout> populate) {
        navigation.reset();
        finishScreenTransition();
        hideKeyboard();
        ViewGroup content = findViewById(android.R.id.content);
        FrameLayout host = (FrameLayout) content.getChildAt(0);
        View previous = host.getChildAt(host.getChildCount() - 1);
        Runnable previousBack = screenBack;
        TextView previousStatus = status;
        boolean wasRoomsVisible = roomsVisible;
        int statusBar = getWindow().getStatusBarColor();
        int navigationBar = getWindow().getNavigationBarColor();
        int systemUi = getWindow().getDecorView().getSystemUiVisibility();
        roomsVisible = false;

        LinearLayout page = column();
        page.setBackgroundColor(cBg());
        page.setClickable(true);
        page.setAccessibilityPaneTitle(title);
        LinearLayout header = row();
        header.setBackgroundColor(cBar());
        header.addView(iconAction(R.drawable.ic_screen_back, "Back", this::navigateBack));
        LinearLayout heading = column();
        heading.addView(label(title, 22, WHITE, true));
        if (!detail.isEmpty()) heading.addView(label(detail, 13, cHeaderSub()));
        header.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout body = column();
        body.setPadding(dp(16), dp(14), dp(16), dp(16));
        scroll.addView(body);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (populate != null) {
            Runnable reload = () -> populate.accept(body);
            page.setTag(reload);
            reload.run();
        }
        applyEdgeToEdgeInsets(page, header, 4, 4, 16, 4);
        host.addView(page, new FrameLayout.LayoutParams(-1, -1));
        page.requestApplyInsets();

        int previousAccessibility = previous.getImportantForAccessibility();
        previous.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        screenBack = () -> {
            finishScreenTransition();
            hideKeyboard();
            screenBack = previousBack;
            status = previousStatus;
            roomsVisible = wasRoomsVisible;
            if (previous.getTag() instanceof Runnable reload) reload.run();
            previous.setVisibility(View.VISIBLE);
            previous.setImportantForAccessibility(previousAccessibility);
            page.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            getWindow().setStatusBarColor(statusBar);
            getWindow().setNavigationBarColor(navigationBar);
            getWindow().getDecorView().setSystemUiVisibility(systemUi);
            slideScreens(host, page, previous, false, () -> {
                host.removeView(page);
                if (wasRoomsVisible) main.post(() -> {
                    if (roomsVisible && host.isAttachedToWindow() && !openPendingNotificationRoom()) fetchRooms();
                });
            });
        };
        slideScreens(host, previous, page, true, () -> previous.setVisibility(View.INVISIBLE));
        return body;
    }

    private void slideScreens(FrameLayout host, View outgoing, View incoming, boolean forward, Runnable finish) {
        int width = host.getWidth();
        if (width == 0 || !ValueAnimator.areAnimatorsEnabled()) {
            finish.run();
            return;
        }
        float offset = width * 0.22f;
        // Set the incoming position before the first frame to avoid flashing the new page.
        incoming.setTranslationX(forward ? width : -offset);
        screenTransition = new AnimatorSet();
        screenTransition.playTogether(
            ObjectAnimator.ofFloat(outgoing, View.TRANSLATION_X, forward ? -offset : width),
            ObjectAnimator.ofFloat(incoming, View.TRANSLATION_X, 0f));
        screenTransition.setDuration(230);
        screenTransition.setInterpolator(new DecelerateInterpolator());
        screenTransition.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                outgoing.setTranslationX(0f);
                screenTransition = null;
                finish.run();
            }
        });
        screenTransition.start();
    }

    private void finishScreenTransition() {
        if (screenTransition != null) screenTransition.end();
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(focus.getWindowToken(), 0);
            focus.clearFocus();
        }
    }

    private View iconAction(int drawable, String desc, Runnable action) {
        ImageView button = new ImageView(this);
        button.setImageResource(drawable);
        button.setScaleType(ImageView.ScaleType.CENTER);
        button.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        button.setContentDescription(desc);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private TextView overflowAction(Consumer<View> onClick) {
        TextView btn = new TextView(this);
        btn.setText("⋮");
        btn.setTextSize(30);
        btn.setMinWidth(dp(48));
        btn.setMinHeight(dp(48));
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(WHITE);
        btn.setGravity(Gravity.CENTER);
        btn.setContentDescription("More options");
        btn.setPadding(dp(8), dp(8), dp(10), dp(8));
        btn.setOnClickListener(onClick::accept);
        return btn;
    }

    private View space(int dpHeight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(dpHeight)));
        return v;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout.LayoutParams bubbleLayout(boolean mine) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = mine ? Gravity.END : Gravity.START;
        params.setMargins(mine ? dp(44) : 0, dp(3), mine ? 0 : dp(44), dp(3));
        return params;
    }

    private TextView label(String text, int size, int color) {
        return label(text, size, color, false);
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(size);
        if (bold) view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(0, dp(1), 0, dp(1));
        return view;
    }

    private EditText field(String hint, int kind, int maxLength) {
        EditText view = new EditText(this);
        view.setHint(hint);
        view.setInputType(kind);
        view.setSingleLine();
        view.setTypeface(Typeface.DEFAULT);
        view.setSaveEnabled(false);
        view.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        view.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maxLength)});
        view.setTextColor(cInk());
        view.setHintTextColor(cMuted());
        view.setTextSize(16);
        view.setPadding(dp(12), dp(9), dp(12), dp(9));
        view.setMinHeight(dp(46));
        view.setBackground(shape(cCard(), 12));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(8);
        view.setLayoutParams(params);
        return view;
    }

    private Button waButton(String label, boolean primary, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setMinHeight(dp(46));
        button.setTextColor(primary ? WHITE : cAccent());
        button.setBackgroundTintList(ColorStateList.valueOf(primary ? PRIMARY_BUTTON : cCard()));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String value(EditText field) {
        return field.getText().toString().trim();
    }

    private String roomMessageTime(long stamp) {
        java.time.LocalDate day = java.time.Instant.ofEpochMilli(stamp)
            .atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        java.time.LocalDate today = java.time.LocalDate.now();
        if (day.equals(today)) return android.text.format.DateFormat.getTimeFormat(this).format(new Date(stamp));
        if (day.equals(today.minusDays(1))) return "Yesterday";
        return DateFormat.getDateInstance(DateFormat.SHORT).format(new Date(stamp));
    }

    private static String formatExpiryShort(long expiresAt) {
        long ms = expiresAt - System.currentTimeMillis();
        if (ms <= 0) return "Expired";
        long d = ms / 86400000;
        long h = (ms % 86400000) / 3600000;
        long m = Math.max(1, (ms % 3600000) / 60000);
        if (d > 0) return d + "d " + h + "h";
        if (h > 0) return h + "h " + m + "m";
        return m + "m";
    }

    private void copyText(String label, String text) {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            toast(label + " copied.");
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private static JSONObject json(Object... pairs) {
        JSONObject body = new JSONObject();
        try {
            for (int i = 0; i < pairs.length; i += 2) body.put((String) pairs[i], pairs[i + 1]);
        } catch (JSONException error) {
            throw new IllegalArgumentException("Invalid request fields", error);
        }
        return body;
    }

    private String errorMessage(Exception error) {
        if (error instanceof HuskyApi.ApiException || error.getClass() == java.io.IOException.class) return error.getMessage();
        return "Couldn’t reach Husky. Check your connection and try again.";
    }

    private void showError(Exception error) {
        if (status != null) {
            status.setVisibility(View.VISIBLE);
            status.setText(errorMessage(error));
        } else {
            toast(errorMessage(error));
        }
    }

    private void showErrorToast(Exception error) {
        toast(errorMessage(error));
    }

    private interface Request { JSONObject execute() throws Exception; }

    private void runSilent(Request request, Consumer<JSONObject> success, Consumer<Exception> failure) {
        runInternal(request, success, failure, false);
    }

    private void run(Request request, Consumer<JSONObject> success, Consumer<Exception> failure) {
        runInternal(request, success, failure, true);
    }

    private void runInternal(Request request, Consumer<JSONObject> success, Consumer<Exception> failure, boolean showWorking) {
        if (busy || destroyed) return;
        int version = viewVersion;
        busy = true;
        if (showWorking && status != null) {
            status.setVisibility(View.VISIBLE);
            status.setText("Working…");
        }
        requests.execute(() -> {
            try {
                JSONObject data = request.execute();
                main.post(() -> {
                    busy = false;
                    if (destroyed || viewVersion != version) {
                        openPendingNotificationRoom();
                        return;
                    }
                    if (status != null) {
                        status.setText("");
                        status.setVisibility(View.GONE);
                    }
                    success.accept(data);
                    openPendingNotificationRoom();
                });
            } catch (Exception error) {
                main.post(() -> {
                    busy = false;
                    if (!destroyed && viewVersion == version) failure.accept(error);
                    openPendingNotificationRoom();
                });
            }
        });
    }
}
