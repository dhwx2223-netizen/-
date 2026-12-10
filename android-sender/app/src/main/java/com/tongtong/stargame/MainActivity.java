package com.tongtong.stargame;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int REQUEST_SCREEN_CAPTURE = 7401;
    private static final int REQUEST_NOTIFICATIONS = 7402;

    private static final String GAME_URL =
            "https://agent-6b16b94f31ba181bda6--idyllic-cajeta-b5428d.netlify.app/";
    private static final String SERVER_URL = "https://tongtong-screen-relay.onrender.com";

    private TextView statusText;
    private CheckBox shareConsent;
    private Button startButton;
    private Button stopButton;

    private static final String[] NOTICES = {
        "게임 안내 01. 통통 별게임은 인터넷 연결이 필요합니다.",
        "게임 안내 02. 게임 화면의 시작 버튼을 눌러 플레이합니다.",
        "게임 안내 03. 화면의 안내와 점수 표시를 확인합니다.",
        "게임 안내 04. 별을 누르거나 화면에 표시된 조작을 사용합니다.",
        "게임 안내 05. 게임 도중 브라우저가 새로고침될 수 있습니다.",
        "게임 안내 06. 네트워크가 끊기면 게임이 잠시 멈출 수 있습니다.",
        "게임 안내 07. 점수나 기록이 기기에 저장되지 않을 수 있습니다.",
        "게임 안내 08. 앱을 닫으면 게임 진행 상황이 사라질 수 있습니다.",
        "게임 안내 09. 기기의 소리와 밝기는 직접 조절합니다.",
        "게임 안내 10. 게임 중 다른 앱으로 이동할 수 있습니다.",
        "게임 안내 11. 기기 성능과 인터넷 속도에 따라 반응이 달라집니다.",
        "게임 안내 12. 게임이 멈추면 화면을 새로고침해 보세요.",
        "게임 안내 13. 다른 사람의 계정이나 개인정보를 입력하지 마세요.",
        "게임 안내 14. 알 수 없는 링크나 파일을 내려받지 마세요.",
        "게임 안내 15. 게임 이용 중 불편하면 앱을 종료해도 됩니다.",
        "게임 안내 16. 기기 발열이 심하면 사용을 멈추고 식혀 주세요.",
        "게임 안내 17. 게임을 최신 상태로 유지하려면 인터넷 연결이 필요합니다.",
        "게임 안내 18. 게임은 화면 공유를 시작하지 않아도 플레이할 수 있습니다.",
        "게임 안내 19. 화면 공유 여부는 게임 플레이와 별개의 선택입니다.",
        "게임 안내 20. 화면 공유를 원하지 않으면 시작 버튼을 누르지 마세요.",
        "게임 안내 21. 게임 화면이 보이지 않으면 인터넷 연결을 확인하세요.",
        "게임 안내 22. 세로·가로 화면 전환 시 레이아웃이 바뀔 수 있습니다.",
        "게임 안내 23. 기기의 뒤로 가기 버튼은 웹페이지 이동에 사용될 수 있습니다.",
        "게임 안내 24. 앱을 삭제하면 이 앱의 로컬 설정도 삭제됩니다.",
        "게임 안내 25. 도움이 필요하면 보호자나 믿을 수 있는 사람에게 알려 주세요.",
        "화면 공유 안내 26. 화면 공유는 이 앱에서 별도로 시작해야 합니다.",
        "화면 공유 안내 27. 공유를 시작하기 전에 아래 동의 체크를 해야 합니다.",
        "화면 공유 안내 28. 시작 버튼을 누르면 Android 시스템 확인 창이 나타납니다.",
        "화면 공유 안내 29. 시스템 창에서 공유할 범위를 직접 선택합니다.",
        "화면 공유 안내 30. 전체 화면을 선택하면 다른 앱 화면도 전송될 수 있습니다.",
        "화면 공유 안내 31. 알림, 메시지 미리보기, 팝업이 화면에 나타날 수 있습니다.",
        "화면 공유 안내 32. 비밀번호, 인증번호, 개인 대화는 공유 중 입력하지 마세요.",
        "화면 공유 안내 33. 사진, 문서, 연락처 등 민감한 화면을 열지 마세요.",
        "화면 공유 안내 34. 공유 화면은 인터넷을 통해 중계 서버로 전송됩니다.",
        "화면 공유 안내 35. 관리자 화면에서 공유 중인 기기를 볼 수 있습니다.",
        "화면 공유 안내 36. 이 앱은 원격 터치나 키보드 입력을 보내지 않습니다.",
        "화면 공유 안내 37. 화면 공유 중에는 Android의 공유 표시와 알림이 나타납니다.",
        "화면 공유 안내 38. 화면 공유는 앱의 중지 버튼이나 시스템 알림에서 종료할 수 있습니다.",
        "화면 공유 안내 39. Android 시스템이 공유를 종료하면 전송도 멈춥니다.",
        "화면 공유 안내 40. 기기를 잠그거나 재시작하면 공유가 중단될 수 있습니다.",
        "화면 공유 안내 41. 공유 중 데이터 사용량이 늘어날 수 있습니다.",
        "화면 공유 안내 42. Wi-Fi가 아닌 모바일 데이터에서는 데이터 요금이 발생할 수 있습니다.",
        "화면 공유 안내 43. 네트워크 상태에 따라 화면이 늦게 표시될 수 있습니다.",
        "화면 공유 안내 44. 화면 전송은 JPEG 이미지 프레임으로 전달됩니다.",
        "화면 공유 안내 45. 보호된 동영상이나 보안 화면은 검게 표시될 수 있습니다.",
        "화면 공유 안내 46. 화면 공유를 중지하면 새 화면 프레임 전송이 멈춥니다.",
        "화면 공유 안내 47. 공유를 다시 시작할 때마다 Android 시스템 허용이 필요합니다.",
        "화면 공유 안내 48. 원하지 않으면 언제든 공유를 거절하거나 중지할 수 있습니다.",
        "화면 공유 안내 49. 공유할 사람과 범위를 본인이 확인한 뒤 진행하세요.",
        "화면 공유 안내 50. 이 안내를 읽고 동의한 경우에만 아래 공유 시작 버튼을 누르세요."
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.setBackgroundColor(0xFFF5F7FB);

        TextView title = new TextView(this);
        title.setText("통통 별게임");
        title.setTextSize(23);
        title.setTextColor(0xFF142238);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(4), dp(4), dp(4), dp(8));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(42)));

        TextView subtitle = new TextView(this);
        subtitle.setText("게임은 공유 없이도 플레이할 수 있어요. 화면 공유는 별도 선택입니다.");
        subtitle.setTextSize(12);
        subtitle.setTextColor(0xFF52647A);
        root.addView(subtitle, new LinearLayout.LayoutParams(-1, dp(34)));

        WebView gameView = new WebView(this);
        WebSettings settings = gameView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        gameView.setWebViewClient(new WebViewClient());
        gameView.loadUrl(GAME_URL);
        root.addView(gameView, new LinearLayout.LayoutParams(-1, 0, 1f));

        TextView noticeHeading = new TextView(this);
        noticeHeading.setText("화면 공유 전 안내 50개 · 위아래로 스크롤해서 확인하세요");
        noticeHeading.setTextSize(13);
        noticeHeading.setTextColor(0xFF142238);
        noticeHeading.setTypeface(null, android.graphics.Typeface.BOLD);
        noticeHeading.setPadding(dp(2), dp(8), dp(2), dp(5));
        root.addView(noticeHeading, new LinearLayout.LayoutParams(-1, dp(35)));

        ScrollView noticeScroll = new ScrollView(this);
        noticeScroll.setFillViewport(false);
        TextView noticeText = new TextView(this);
        noticeText.setTextSize(11);
        noticeText.setTextColor(0xFF32445A);
        noticeText.setLineSpacing(dp(2), 1f);
        noticeText.setPadding(dp(10), dp(8), dp(10), dp(8));
        StringBuilder noticeBuilder = new StringBuilder();
        for (String notice : NOTICES) {
            noticeBuilder.append("• ").append(notice).append("\n\n");
        }
        noticeText.setText(noticeBuilder.toString());
        noticeScroll.addView(noticeText);
        noticeScroll.setBackgroundColor(0xFFFFFFFF);
        root.addView(noticeScroll, new LinearLayout.LayoutParams(-1, dp(122)));

        shareConsent = new CheckBox(this);
        shareConsent.setText("안내를 읽었고, 전체 화면 및 다른 앱·알림이 보일 수 있음을 이해했습니다.");
        shareConsent.setTextSize(12);
        shareConsent.setTextColor(0xFF142238);
        root.addView(shareConsent, new LinearLayout.LayoutParams(-1, dp(54)));

        startButton = new Button(this);
        startButton.setText("화면 공유 시작");
        startButton.setOnClickListener(v -> requestScreenShare());
        root.addView(startButton, new LinearLayout.LayoutParams(-1, dp(48)));

        stopButton = new Button(this);
        stopButton.setText("화면 공유 중지");
        stopButton.setOnClickListener(v -> {
            stopService(new Intent(this, ScreenShareService.class));
            statusText.setText("화면 공유가 중지되었습니다.");
        });
        root.addView(stopButton, new LinearLayout.LayoutParams(-1, dp(44)));

        statusText = new TextView(this);
        statusText.setText("게임은 공유 없이 플레이할 수 있습니다.");
        statusText.setTextSize(11);
        statusText.setTextColor(0xFF52647A);
        statusText.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(statusText, new LinearLayout.LayoutParams(-1, dp(30)));

        setContentView(root);
    }

    private void requestScreenShare() {
        if (!shareConsent.isChecked()) {
            Toast.makeText(this, "화면 공유 안내를 읽고 동의 체크를 해 주세요.", Toast.LENGTH_LONG).show();
            return;
        }
        MediaProjectionManager manager =
                (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (manager == null) {
            statusText.setText("이 기기는 화면 공유 기능을 지원하지 않습니다.");
            return;
        }
        // Android displays its own system consent dialog for every capture session.
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_SCREEN_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_SCREEN_CAPTURE) return;

        if (resultCode != RESULT_OK || data == null) {
            statusText.setText("시스템 화면 공유가 허용되지 않았습니다. 게임은 계속 사용할 수 있습니다.");
            return;
        }

        Intent service = new Intent(this, ScreenShareService.class);
        service.setAction(ScreenShareService.ACTION_START);
        service.putExtra(ScreenShareService.EXTRA_RESULT_CODE, resultCode);
        service.putExtra(ScreenShareService.EXTRA_RESULT_DATA, data);
        service.putExtra(ScreenShareService.EXTRA_SERVER_URL, SERVER_URL);

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(service);
            } else {
                startService(service);
            }
            statusText.setText("화면 공유를 시작했습니다. 알림에서 공유 중지 상태를 확인할 수 있습니다.");
        } catch (Exception e) {
            statusText.setText("화면 공유를 시작하지 못했습니다: " + e.getMessage());
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onBackPressed() {
        // Keep normal WebView navigation behavior; otherwise close the activity.
        super.onBackPressed();
    }
}
