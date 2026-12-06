package app.disco.mot;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** L'appli : la page Disco, embarquée dans le téléphone. */
public class MainActivity extends Activity {
    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(0xFF0C0C0C);
        getWindow().setNavigationBarColor(0xFF0C0C0C);

        web = new WebView(this);
        web.setBackgroundColor(0xFF0C0C0C);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        web.setWebViewClient(new WebViewClient());
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");

        // remet le widget à jour à chaque ouverture de l'appli
        sendBroadcast(new Intent(this, DiscoWidget.class).setAction(DiscoWidget.REFRESH));
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }
}
