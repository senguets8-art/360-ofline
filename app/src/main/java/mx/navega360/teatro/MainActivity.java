package mx.navega360.teatro;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Message;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.view.Gravity;
import android.widget.Toast;
import java.io.ByteArrayInputStream;
import androidx.webkit.WebViewAssetLoader;

/** Versión offline: carga exclusivamente los recursos incluidos en el APK. */
public class MainActivity extends Activity {
    private static final int DARK = Color.rgb(9, 22, 35);
    private static final String LOCAL_HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://appassets.androidplatform.net/assets/tour/index.html";
    private FrameLayout container;
    private WebView webView;
    private ProgressBar spinner;
    private WebViewAssetLoader localAssets;

    @SuppressLint("SetJavaScriptEnabled")
    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(DARK);
        getWindow().setNavigationBarColor(DARK);
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        container = new FrameLayout(this);
        container.setBackgroundColor(DARK);
        setContentView(container);
        localAssets = new WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
            .build();

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        WebSettings webSettings = webView.getSettings();
        webSettings.setJavaScriptEnabled(true);
        webSettings.setDomStorageEnabled(true);
        webSettings.setMediaPlaybackRequiresUserGesture(false);
        webSettings.setAllowFileAccess(false);
        webSettings.setAllowContentAccess(false);
        webSettings.setAllowFileAccessFromFileURLs(false);
        webSettings.setAllowUniversalAccessFromFileURLs(false);
        webSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        webSettings.setSupportMultipleWindows(true);
        webSettings.setJavaScriptCanOpenWindowsAutomatically(false);
        webSettings.setLoadsImagesAutomatically(true);
        webSettings.setCacheMode(WebSettings.LOAD_DEFAULT);

        webView.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (isLocal(uri)) return localAssets.shouldInterceptRequest(uri);
                // No descargamos recursos de internet: toda la visita funciona sin conexión.
                return emptyResponse();
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (isLocal(uri)) return false;
                if (request.isForMainFrame()) openExternal(uri);
                return true;
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame() && isLocal(request.getUrl())) {
                    new AlertDialog.Builder(MainActivity.this)
                      .setTitle("Navega360 sin conexión")
                      .setMessage("No se pudieron abrir los archivos del recorrido incluidos en el APK. Revisa que el ZIP se haya incorporado antes de compilar.")
                      .setPositiveButton("Reintentar", (d,w) -> webView.reload())
                      .setNegativeButton("Cerrar",(d,w) -> finish()).show();
                }
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (spinner != null) spinner.setVisibility(View.GONE);
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view,int progress) {
                if (progress>=100 && spinner!=null) spinner.setVisibility(View.GONE);
            }
            // Los hotspots externos pueden usar window.open / target=_blank.
            @Override public boolean onCreateWindow(WebView view,boolean dialog,boolean isUserGesture,Message resultMsg) {
                if (!isUserGesture) return false;
                WebView popup = new WebView(MainActivity.this);
                popup.setWebViewClient(new WebViewClient() {
                    boolean visited = false;
                    private void handle(Uri u) {
                        if (visited || u == null || "about".equals(u.getScheme())) return;
                        visited = true;
                        if (!isLocal(u)) openExternal(u);
                        popup.post(() -> { if(popup.getParent() instanceof ViewGroup)
                            ((ViewGroup)popup.getParent()).removeView(popup); popup.destroy(); });
                    }
                    @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r) {
                        handle(r.getUrl());return true;
                    }
                    @Override public void onPageStarted(WebView v,String url, android.graphics.Bitmap icon) {
                        handle(Uri.parse(url));
                    }
                });
                container.addView(popup, new FrameLayout.LayoutParams(1,1));
                WebView.WebViewTransport transport = (WebView.WebViewTransport)resultMsg.obj;
                transport.setWebView(popup);
                resultMsg.sendToTarget();
                return true;
            }
        });
        container.addView(webView, new FrameLayout.LayoutParams(-1,-1));
        spinner = new ProgressBar(this);
        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(48,48,Gravity.CENTER);
        container.addView(spinner,layout);
        webView.loadUrl(HOME); // Sin pantalla de configuración ni dirección de Cloudflare.
    }
    private boolean isLocal(Uri uri) {
        return uri != null && "https".equalsIgnoreCase(uri.getScheme()) &&
          LOCAL_HOST.equalsIgnoreCase(uri.getHost()) &&
          (uri.getPath() != null && uri.getPath().startsWith("/assets/tour/"));
    }
    private WebResourceResponse emptyResponse() {
        WebResourceResponse response = new WebResourceResponse("text/plain", "UTF-8",
           new ByteArrayInputStream(new byte[0]));
        response.setStatusCodeAndReasonPhrase(403, "Offline: recurso no disponible");
        return response;
    }
    private void openExternal(Uri uri) {
        if(uri==null || !("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()) ||
            "geo".equals(uri.getScheme()))) return;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW,uri);
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,"No hay aplicación para abrir el enlace.",Toast.LENGTH_LONG).show();
        }
    }
    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else new AlertDialog.Builder(this).setTitle("Salir de Navega360")
            .setPositiveButton("Salir",(d,w)->finish())
            .setNegativeButton("Continuar",null).show();
    }
    @Override protected void onDestroy() {
        if(webView!=null) { webView.destroy(); webView=null; }
        super.onDestroy();
    }
}
