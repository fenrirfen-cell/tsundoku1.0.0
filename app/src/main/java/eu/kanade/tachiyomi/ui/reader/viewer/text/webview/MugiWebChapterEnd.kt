package eu.kanade.tachiyomi.ui.reader.viewer.text.webview

import android.os.SystemClock
import android.util.Base64
import android.webkit.JavascriptInterface
import android.widget.FrameLayout
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import coil3.imageLoader
import coil3.request.allowHardware
import coil3.toBitmap
import eu.kanade.presentation.category.visualName
import eu.kanade.presentation.manga.MugiBook
import eu.kanade.presentation.reader.EndArt
import eu.kanade.presentation.reader.EndInk
import eu.kanade.presentation.reader.FolderPicker
import eu.kanade.presentation.reader.MugiChapterEndActions
import eu.kanade.presentation.reader.MugiChapterEndPrompt
import eu.kanade.presentation.reader.MugiChapterEndState
import eu.kanade.presentation.reader.RowUi
import eu.kanade.presentation.reader.chapterLabel
import eu.kanade.presentation.reader.motionOff
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import tachiyomi.domain.category.model.Category
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.manga.model.Manga

/**
 * The approved chapter ending inside the novel WebView reader. The WebView draws its own HTML, so the panel is the
 * same design written as HTML/CSS (same texts, sizes in dp ≈ CSS px, same palette and artwork), placed in the chapter
 * container before paged mode splits the page — it scrolls and pages with the text, with nothing covering it.
 *
 * Every decision and action is the native code the Compose panel uses ([MugiChapterEndActions],
 * [MugiChapterEndState]); the page only shows state and reports taps. Chapter HTML comes from third-party sources,
 * so the bridge accepts an action only with this page's random token AND within a moment of a real finger lift on
 * the WebView (recorded natively), and only when it fits the state shown. Titles are set as text, never as HTML.
 * Images are data: URIs (artwork from the app, the cover from the app's image cache only — no network).
 */
internal class MugiWebChapterEnd(
    private val activity: ReaderActivity,
    private val container: FrameLayout,
    private val evaluateJs: (String) -> Unit,
) {
    private val scope = MainScope()
    private var token = ""
    private var manga: Manga? = null
    private var finished: Chapter? = null
    private var hasNext = false
    private var profile = ""
    private var ink = EndInk(false, false)
    private var ending: MugiChapterEndState.Ending? = null
    private var row: RowUi = RowUi.None
    private var inLibrary = false
    private var busy = false
    private var error: String? = null
    private var picker: ComposeView? = null

    /** Set natively from the WebView's own touch listener; page scripts can't fake it. */
    @Volatile var lastTouchUpAt = 0L

    /** JS interface (name [JS_NAME]); binder thread → main thread. */
    inner class Bridge {
        @JavascriptInterface
        fun action(pageToken: String, name: String) {
            if (!MugiChapterEndState.webTapAccepted(pageToken, token, SystemClock.uptimeMillis(), lastTouchUpAt)) return
            MugiChapterEndState.markControlTap(SystemClock.uptimeMillis())
            activity.runOnUiThread { onAction(name) }
        }
    }

    /**
     * Adds the ending after the current chapter (call before paged mode is injected). [light] = light page colour;
     * [paged] = horizontal paged mode (LTR cue).
     */
    fun inject(manga: Manga, finished: Chapter, next: Chapter?, light: Boolean, paged: Boolean) {
        token = java.util.UUID.randomUUID().toString()
        this.manga = manga
        this.finished = finished
        this.hasNext = next != null
        profile = MugiChapterEndActions.profile(activity)
        ink = EndInk(light, MugiBook.voyage)
        ending = if (next != null) MugiChapterEndState.Ending.NEXT else null
        row = MugiChapterEndActions.initialRow(manga, finished, profile)
        inLibrary = manga.favorite
        busy = false
        error = null
        val direction = if (paged) MugiChapterEndState.Direction.LTR else MugiChapterEndState.Direction.VERTICAL_SCROLL
        val setup = JSONObject()
            .put("token", token)
            .put("title", manga.title)
            .put("current", chapterLabel(finished))
            .put("next", next?.let { "Next · " + chapterLabel(it) } ?: "")
            .put("cue", MugiChapterEndState.cueText(direction))
            .put("arrow", MugiChapterEndState.arrow(direction).name)
            .put("light", light)
            .put("motion", !motionOff(activity))
            .put("text", hex(ink.text)).put("muted", hex(ink.muted)).put("accent", hex(ink.accent))
            .put("saved", hex(ink.saved)).put("error", hex(ink.error))
        evaluateJs(script(setup))
        push()
        val t = token
        scope.launch {
            val e = MugiChapterEndActions.ending(activity, manga, finished, hasNext)
            if (t != token) return@launch
            ending = e
            push()
            artUri(e)?.let { if (t == token) evaluateJs("window.__mugiEnd && window.__mugiEnd.art(${JSONObject.quote(it)});") }
        }
        scope.launch {
            val resolved = MugiChapterEndActions.resolveRow(manga, finished, profile)
            if (t != token || resolved == null || !MugiChapterEndActions.sameProfile(activity, profile)) return@launch
            inLibrary = resolved.first
            if (row !is RowUi.Declined) row = resolved.second
            push()
        }
        scope.launch {
            coverUri(manga)?.let { if (t == token) evaluateJs("window.__mugiEnd && window.__mugiEnd.cover(${JSONObject.quote(it)});") }
        }
    }

    /** Removes the panel (a new document or chapter set). */
    fun clear() {
        token = ""
        evaluateJs("(function(){var e=document.getElementById('$ELEMENT_ID'); if(e) e.remove(); window.__mugiEnd=null;})();")
    }

    fun destroy() {
        token = ""
        picker?.let { container.removeView(it) }
        picker = null
        scope.cancel()
    }

    // ------------------------------------------------------------------ actions

    private fun onAction(name: String) {
        val m = manga ?: return
        if (busy || !MugiChapterEndActions.sameProfile(activity, profile)) return
        val r = row
        when {
            name == "next" && hasNext -> activity.loadNextChapter()
            name == "primary" && r is RowUi.Offer -> when {
                r.auto != null -> save(m, listOf(r.auto.id), r.folders)
                r.folders.isEmpty() -> save(m, emptyList(), r.folders)
                else -> pick(r.folders, "Add") { save(m, listOf(it.id), r.folders) }
            }
            name == "secondary" && r is RowUi.Offer -> {
                MugiChapterEndPrompt.dismiss(m.id)
                row = RowUi.Declined
                push()
            }
            name == "primary" && r is RowUi.Saved && r.folders.isNotEmpty() -> pick(r.folders, "Move") { to ->
                busy = true
                scope.launch {
                    MugiChapterEndActions.move(m, to, profile)
                    busy = false
                    (row as? RowUi.Saved)?.let { row = it.copy(folderIds = listOf(to.id)) }
                    push()
                }
            }
            name == "secondary" && r is RowUi.Saved -> {
                busy = true; push()
                scope.launch {
                    val done = MugiChapterEndActions.undo(activity, m, profile)
                    busy = false
                    if (done) {
                        inLibrary = false
                        row = RowUi.Offer(MugiChapterEndActions.autoTarget(m, r.folders), r.folders)
                        error = null
                    } else {
                        error = "Couldn't undo. It's still in your library."
                    }
                    push()
                }
            }
        }
    }

    private fun save(m: Manga, ids: List<Long>, folders: List<Category>) {
        busy = true; error = null; push()
        scope.launch {
            val ok = MugiChapterEndActions.save(m, ids, profile)
            busy = false
            if (!MugiChapterEndActions.sameProfile(activity, profile)) return@launch
            if (ok) {
                inLibrary = true
                row = RowUi.Saved(ids, folders)
            } else {
                error = "Couldn't add it. Try again."
            }
            push()
        }
    }

    /** The app's own folder picker (the same bottom sheet as everywhere), hosted over the reader. */
    private fun pick(folders: List<Category>, action: String, onPick: (Category) -> Unit) {
        picker?.let { container.removeView(it) }
        val view = ComposeView(activity)
        fun close() { container.removeView(view); if (picker === view) picker = null }
        view.setContent {
            eu.kanade.presentation.theme.TachiyomiTheme {
                FolderPicker(folders, onDismiss = { close() }, action = action) { picked -> close(); onPick(picked) }
            }
        }
        picker = view
        container.addView(view, FrameLayout.LayoutParams(1, 1))
    }

    // ------------------------------------------------------------------ state → page

    private fun push() {
        val e = ending
        val r = row
        val (heading, sub) = when (e) {
            MugiChapterEndState.Ending.CAUGHT_UP -> "You're all caught up" to "${finished?.let(::chapterLabel)} complete"
            MugiChapterEndState.Ending.STORY_COMPLETE -> "Story complete" to "The End"
            else -> (finished?.let(::chapterLabel) ?: "") to "Complete"
        }
        val folderName = (r as? RowUi.Saved)?.let { s -> s.folders.firstOrNull { it.id == s.folderIds.firstOrNull() }?.visualName(activity) ?: "Library" }
        val auto = (r as? RowUi.Offer)?.auto?.visualName(activity)
        val state = JSONObject()
            .put("ready", e != null)
            .put("ending", e?.name ?: "")
            .put("heading", heading).put("sub", sub)
            .put("meta", when {
                error != null -> error
                inLibrary -> "In your library"
                auto != null -> "$auto · Auto-sort"
                else -> if (manga?.isNovel == true) "Novel" else "Comic"
            })
            .put("metaKind", when { error != null -> "error"; inLibrary -> "saved"; else -> "muted" })
            .put("row", when (r) { is RowUi.Offer -> "offer"; is RowUi.Saved -> "saved"; RowUi.Declined -> "declined"; RowUi.None -> "none" })
            .put("primary", when (r) {
                is RowUi.Offer -> if (busy) "Adding…" else if (r.auto != null || r.folders.isEmpty()) "+ Add to library" else "Choose folder"
                is RowUi.Saved -> "$folderName ▾"
                else -> ""
            })
            .put("secondary", when (r) { is RowUi.Offer -> "Not now"; is RowUi.Saved -> "Undo"; else -> "" })
            .put("busy", busy)
        evaluateJs("window.__mugiEnd && window.__mugiEnd.update(${state});")
    }

    private suspend fun artUri(e: MugiChapterEndState.Ending): String? = withContext(Dispatchers.IO) {
        val id = EndArt.res(e)
        artCache[id] ?: runCatching {
            activity.resources.openRawResource(id).use { it.readBytes() }
        }.getOrNull()?.let { "data:image/webp;base64," + Base64.encodeToString(it, Base64.NO_WRAP) }?.also { artCache[id] = it }
    }

    /** The cover from the app's image cache only (memory/disk), never fetched here; small JPEG. */
    private suspend fun coverUri(m: Manga): String? = runCatching {
        val request = coil3.request.ImageRequest.Builder(activity)
            .data(m)
            .size(216, 324)
            .allowHardware(false)
            .networkCachePolicy(coil3.request.CachePolicy.DISABLED)
            .build()
        val bmp = (activity.imageLoader.execute(request) as? coil3.request.SuccessResult)?.image?.toBitmap() ?: return@runCatching null
        withContext(Dispatchers.Default) {
            val out = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
            "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }.getOrNull()

    private fun hex(c: androidx.compose.ui.graphics.Color): String {
        val argb = c.toArgb()
        return String.format("#%06X", argb and 0xFFFFFF)
    }

    companion object {
        const val JS_NAME = "MugiEnd"
        const val ELEMENT_ID = "mugi-chapter-end"
        private val artCache = java.util.concurrent.ConcurrentHashMap<Int, String>()

        /**
         * The panel: built with DOM calls (text via textContent), event listeners hold the token in a closure and
         * ignore synthetic (untrusted) clicks. Sizes in CSS px = dp; layout keeps fixed heights so updates never move
         * the text above or below.
         */
        private fun script(setup: JSONObject): String = """
(function(){
  var S = $setup;
  var old = document.getElementById('$ELEMENT_ID'); if (old) old.remove();
  var host = document.getElementById('${NovelWebViewChapterMeta.TSUNDOKU_CHAPTERS_CONTAINER_ID}') || document.body;
  var br = window.$JS_NAME;
  function el(tag, css, parent){ var e=document.createElement(tag); if(css) e.style.cssText=css; if(parent) parent.appendChild(e); return e; }
  var serif = 'font-family: serif !important;';
  var root = el('div', 'max-width:480px;margin:32px auto 0;padding:0 8px calc(40px + var(${NovelWebViewChapterMeta.CSS_VAR_SAFE_BOTTOM}, 0px));text-align:center;visibility:hidden;color:'+S.text+';'+(S.motion?'opacity:0;transform:translateY(12px);transition:opacity 280ms ease-out, transform 280ms ease-out;':''));
  root.id = '$ELEMENT_ID'; root.setAttribute('role','region'); root.setAttribute('aria-label','Chapter end');
  // illustration: fixed 405:370 box; on light pages a deliberate black vignette; edges fade out
  var artBox = el('div', 'width:min(92%,360px);aspect-ratio:405/370;margin:0 auto;'+(S.light?'background:#000;border-radius:28px;overflow:hidden;':''), root);
  var art = el('img', 'width:100%;height:100%;object-fit:contain;display:block;visibility:hidden;'+
    '-webkit-mask-image:linear-gradient(to bottom,#000 78%,transparent),linear-gradient(to right,transparent,#000 6%,#000 94%,transparent);-webkit-mask-composite:source-in;mask-composite:intersect;', artBox);
  art.alt = '';
  var h = el('div', serif+'font-size:30px;line-height:36px;margin-top:4px;', root); h.setAttribute('role','heading'); h.setAttribute('aria-level','2');
  var subRow = el('div', 'display:flex;align-items:center;justify-content:center;margin-top:2px;', root);
  function line(){ return el('span','width:36px;height:1px;flex:none;background:'+S.accent+';opacity:.55;', subRow); }
  line(); var sub = el('em', serif+'font-size:18px;padding:0 12px;opacity:.92;', subRow); line();
  // cover + title
  var book = el('div', 'display:flex;align-items:center;margin:18px auto 0;max-width:420px;text-align:left;', root);
  var cover = el('div', 'width:72px;aspect-ratio:2/3;border-radius:6px;flex:none;background:rgba(127,127,127,.18);background-size:cover;background-position:center;', book);
  el('span', 'width:1px;height:84px;margin:0 16px;flex:none;background:'+S.muted+';opacity:.35;', book);
  var info = el('div', 'flex:1;min-width:0;', book);
  var title = el('div', serif+'font-size:21px;line-height:26px;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;overflow:hidden;', info);
  title.textContent = S.title;
  var meta = el('div', serif+'font-size:14px;margin-top:6px;min-height:22px;transition:color 250ms;', info);
  // the two buttons (same geometry before and after saving)
  var row = el('div', 'display:flex;gap:12px;margin:16px auto 0;max-width:420px;min-height:48px;transition:opacity 250ms;', root);
  function btn(primary){
    var b = el('button', serif+'flex:1;min-height:48px;padding:8px 10px;border-radius:10px;background:transparent;color:'+S.text+';font-size:16px;'+
      'border:1px solid '+S.accent+';', row);
    b.style.borderColor = 'color-mix(in srgb, '+S.accent+' '+(primary?85:38)+'%, transparent)';
    return b;
  }
  var b1 = btn(true), b2 = btn(false);
  var declined = el('div', 'flex:1;display:none;align-items:center;justify-content:center;font-size:14px;color:'+S.muted+';', row);
  declined.textContent = 'You can add it any time from the book page.';
  // star divider
  var star = el('div', 'display:flex;align-items:center;margin:18px 0 10px;', root);
  el('span', 'flex:1;height:1px;background:linear-gradient(to right,transparent,'+S.accent+');opacity:.55;', star);
  var svg = document.createElementNS('http://www.w3.org/2000/svg','svg'); svg.setAttribute('viewBox','0 0 18 18'); svg.setAttribute('width','18'); svg.setAttribute('height','18'); svg.style.margin='0 10px';
  var p = document.createElementNS('http://www.w3.org/2000/svg','path'); p.setAttribute('d','M9 0 L10.6 7.4 L18 9 L10.6 10.6 L9 18 L7.4 10.6 L0 9 L7.4 7.4 Z'); p.setAttribute('fill',S.text); p.setAttribute('opacity','.9'); svg.appendChild(p); star.appendChild(svg);
  el('span', 'flex:1;height:1px;background:linear-gradient(to left,transparent,'+S.accent+');opacity:.55;', star);
  // status / next cue
  var status = el('div', serif+'min-height:48px;display:flex;flex-direction:column;align-items:center;justify-content:center;border-radius:12px;padding:4px 12px;', root);
  var stLine = el('div', 'font-size:20px;', status);
  var stCue = el('div', 'font-size:14px;font-style:italic;color:'+S.muted+';margin-top:2px;', status);
  host.appendChild(root);

  function send(name){ return function(e){ if (!e || !e.isTrusted || !br) return; e.preventDefault(); e.stopPropagation(); br.action(S.token, name); }; }
  b1.addEventListener('click', send('primary'));
  b2.addEventListener('click', send('secondary'));
  status.addEventListener('click', function(e){ if (status.dataset.next === '1') send('next')(e); });

  window.__mugiEnd = {
    art: function(uri){ art.src = uri; art.onload = function(){ art.style.visibility = 'visible'; }; },
    cover: function(uri){ cover.style.backgroundImage = 'url("' + uri + '")'; },
    update: function(u){
      h.textContent = u.heading; sub.textContent = u.sub;
      meta.textContent = (u.metaKind === 'saved' ? '✓ ' : '') + u.meta;
      meta.style.color = u.metaKind === 'error' ? S.error : u.metaKind === 'saved' ? S.saved : S.muted;
      row.style.display = u.row === 'none' ? 'none' : 'flex';
      var showBtns = u.row === 'offer' || u.row === 'saved';
      b1.style.display = b2.style.display = showBtns ? '' : 'none';
      declined.style.display = u.row === 'declined' ? 'flex' : 'none';
      b1.textContent = u.primary; b2.textContent = u.secondary; b1.disabled = b2.disabled = !!u.busy;
      b1.setAttribute('aria-label', u.row === 'saved' ? 'Folder: ' + u.primary.replace(' ▾','') + '. Change folder' : u.primary + ', ' + S.title);
      b2.setAttribute('aria-label', u.row === 'saved' ? 'Undo, remove ' + S.title + ' from your library' : 'Not now, don’t suggest this book again');
      status.dataset.next = u.ending === 'NEXT' ? '1' : '0';
      status.setAttribute('role', u.ending === 'NEXT' ? 'button' : 'text');
      stCue.style.display = u.ending === 'NEXT' ? '' : 'none';
      if (u.ending === 'NEXT') {
        var a = S.arrow === 'LEFT_BEFORE' ? '←  ' : '', z = S.arrow === 'RIGHT_AFTER' ? '  →' : S.arrow === 'DOWN_AFTER' ? '  ↓' : '';
        stLine.textContent = a + S.next + z; stLine.style.color = S.text; stCue.textContent = S.cue;
      } else if (u.ending === 'CAUGHT_UP') { stLine.textContent = '●  Waiting for the next chapter'; stLine.style.color = S.text; }
      else if (u.ending === 'STORY_COMPLETE') { stLine.textContent = '✓  Journey completed'; stLine.style.color = S.text; }
      else { stLine.textContent = 'No next chapter available'; stLine.style.color = S.muted; }
      if (u.ready) { root.style.visibility = 'visible'; root.style.opacity = '1'; root.style.transform = 'none'; }
    },
  };
})();
""".trimIndent()
    }
}
