package com.kekestudio.kimchi

/**
 * 해줘 '유튜브 쇼츠 계속 보기'(2026-11-16 사용자 "유튜브 쇼츠를 열고 자동으로 계속 보기도 만들어줘").
 * 앱 안 브라우저로 m.youtube.com/shorts 를 열고, 영상이 끝나 갈 때 페이지의 '다음 동영상' 버튼을 눌러 넘긴다(쇼츠는 원래 반복 재생).
 * 넘기기는 페이지 안 타이머가 하고, 앱은 몇 초마다 타이머가 살아 있는지만 본다(페이지가 새로 뜨면 다시 넣음). 브라우저를 닫거나 '그만'이면 멈춘다.
 */
object ShortsAuto {
    @Volatile var running = false; private set
    /** 화면 전체로 보기 켜고 끄기(MainActivity) */
    @Volatile var onState: ((Boolean) -> Unit)? = null
    @Volatile private var until = 0L
    const val URL = "https://m.youtube.com/shorts"

    // 페이지 안: 0.5초마다 영상이 끝 0.4초 전이면(또는 반복으로 처음으로 돌아가면) '다음 동영상'을 누른다. 한 영상에 한 번만
    private const val JS = """(function(){
      if (window.__kShorts) return 'alive';
      var last=-1, done='';
      window.__kShorts=setInterval(function(){
        var v=[].slice.call(document.querySelectorAll('video')).find(function(x){var r=x.getBoundingClientRect();return r.height>100&&r.top<innerHeight&&r.bottom>0}); if(!v||!v.duration) return;
        if(v.paused){ try{ var pr=v.play(); if(pr&&pr.catch) pr.catch(function(){}); }catch(e){} }
        var id=location.pathname, wrapped = last > v.duration-1.2 && v.currentTime < 0.8;
        last=v.currentTime;
        if(done==id) return;
        if(v.currentTime > v.duration-0.4 || wrapped){
          done=id;
          var b=[].slice.call(document.querySelectorAll('button')).find(function(x){return /^(다음 동영상|Next video|下一个视频|下一部影片|次の動画)$/.test(x.getAttribute('aria-label')||'')});
          if(b) b.click(); else { var s=document.scrollingElement; s.scrollBy(0, innerHeight); }
        }
      }, 500);
      return 'started';
    })()"""

    private const val STOP = "(function(){ if(window.__kShorts){ clearInterval(window.__kShorts); window.__kShorts=null; } [].slice.call(document.querySelectorAll('video')).forEach(function(v){ try{ v.pause(); }catch(e){} }); return 'stopped' })()"
    /** 말로 '그만'해서 멈췄으면 답이 끝날 때 브라우저도 닫는다(MainActivity) */
    @Volatile var justStopped = false

    /** 시작. minutes=0 이면 멈출 때까지 */
    fun start(minutes: Int): String {
        if (running) { until = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L; return "이미 쇼츠를 계속 보는 중" + (if (minutes > 0) "($minutes 분 뒤 멈춤으로 바꿈)" else "") }
        Browser.sizeIfHidden(); Browser.showNow(); Browser.setAutoplay(true); Browser.open(URL)
        running = true; until = if (minutes > 0) System.currentTimeMillis() + minutes * 60_000L else 0L
        onState?.invoke(true)
        Thread {
            while (running) {
                if (!Browser.currentUrl().contains("youtube.com")) { stop(); break }      // 다른 곳으로 가면 끝
                if (until > 0 && System.currentTimeMillis() > until) { stop(); break }
                runCatching { Browser.evalJs(JS) }
                Thread.sleep(3000)
            }
        }.start()
        return "쇼츠 계속 보기 시작" + if (minutes > 0) "($minutes 분)" else "(멈출 때까지)"
    }

    fun stop(): String {
        if (!running) return "쇼츠 계속 보기가 켜져 있지 않음"
        running = false; justStopped = true; onState?.invoke(false)
        val view = Browser.web
        view?.post {
            if (!running) {
                view.evaluateJavascript(STOP, null)
                view.settings.mediaPlaybackRequiresUserGesture = true
            }
        }
        return "쇼츠 계속 보기를 멈췄음"
    }
}
