#!/usr/bin/env python3
"""Suare ikon takımı. Tek kaynak burası: hem ikon/svg/*.svg hem de uygulamadaki data/Faces.kt buradan üretilir.

Kurallar: 320x180 sıcak beyaz panel; simge ortada, 96 birim yüksek; çizgi 12 birim; koyu gri mürekkep;
her ikonda tek renk ve o renk yalnızca tek işlevde.
"""
import math, pathlib
ROOT = pathlib.Path(__file__).resolve().parent
INK, PANEL, W = "#2A2927", "#E9E6DE", 12
f = lambda v: ("%.2f" % v).rstrip("0").rstrip(".")
def poly(*p): return "M" + "L".join(f"{f(x)},{f(y)}" for x, y in p) + "Z"
def disc(x, y, r): return f"M{f(x-r)},{f(y)}A{f(r)},{f(r)} 0 1,1 {f(x+r)},{f(y)}A{f(r)},{f(r)} 0 1,1 {f(x-r)},{f(y)}Z"
def rect(x, y, w, h, r=0):
    if not r: return poly((x, y), (x+w, y), (x+w, y+h), (x, y+h))
    return (f"M{f(x+r)},{f(y)}L{f(x+w-r)},{f(y)}A{f(r)},{f(r)} 0 0,1 {f(x+w)},{f(y+r)}L{f(x+w)},{f(y+h-r)}A{f(r)},{f(r)} 0 0,1 {f(x+w-r)},{f(y+h)}"
            f"L{f(x+r)},{f(y+h)}A{f(r)},{f(r)} 0 0,1 {f(x)},{f(y+h-r)}L{f(x)},{f(y+r)}A{f(r)},{f(r)} 0 0,1 {f(x+r)},{f(y)}Z")
def arc(cx, cy, r, a0, a1):
    p = lambda a: (cx + r*math.cos(math.radians(a)), cy + r*math.sin(math.radians(a)))
    (x0, y0), (x1, y1) = p(a0), p(a1)
    return f"M{f(x0)},{f(y0)}A{f(r)},{f(r)} 0 {int(abs(a1-a0) > 180)},{int(a1 > a0)} {f(x1)},{f(y1)}"
def play(cx, cy, h):  # ağırlık merkezi (cx, cy) olan eşkenar üçgen
    w = h * .866
    return poly((cx - w/3, cy - h/2), (cx + 2*w/3, cy), (cx - w/3, cy + h/2))
def dots(cx, cy, r, a0, a1, n, s): return "".join(disc(cx + r*math.cos(math.radians(a0+(a1-a0)*i/(n-1))), cy + r*math.sin(math.radians(a0+(a1-a0)*i/(n-1))), s) for i in range(n))
F = lambda d, c=INK: (d, c, 0)
S = lambda d, c=INK, w=W: (d, c, w)

def line(*p): return "M" + "L".join(f"{f(x)},{f(y)}" for x, y in p)
def at(cx, cy, r, a): return cx + r*math.cos(math.radians(a)), cy + r*math.sin(math.radians(a))
def sector(cx, cy, r, a0, a1): return f"M{f(cx)},{f(cy)}" + arc(cx, cy, r, a0, a1).replace("M", "L", 1) + "Z"
def ell(cx, cy, rx, ry): return f"M{f(cx-rx)},{f(cy)}A{f(rx)},{f(ry)} 0 1,1 {f(cx+rx)},{f(cy)}A{f(rx)},{f(ry)} 0 1,1 {f(cx-rx)},{f(cy)}Z"
def lens(cx, cy, hw, r): return f"M{f(cx-hw)},{f(cy)}A{f(r)},{f(r)} 0 0,1 {f(cx+hw)},{f(cy)}A{f(r)},{f(r)} 0 0,1 {f(cx-hw)},{f(cy)}Z"
def dia(cx, cy, r): return poly((cx, cy-r), (cx+r, cy), (cx, cy+r), (cx-r, cy))
def ngon(cx, cy, r, n, a): return poly(*(at(cx, cy, r, a + 360*i/n) for i in range(n)))
def spoke(cx, cy, r0, r1, a): return line(at(cx, cy, r0, a), at(cx, cy, r1, a))
def arrow(x, tip, tail, d):  # d: +1 aşağı, -1 yukarı
    b = tip - d*30
    return poly((x-27, b), (x+27, b), (x, tip)) + rect(x-7, min(b, tail), 14, abs(b-tail))
def wave(y, x0=100, n=4, s=30, r=18):
    return f"M{f(x0)},{f(y)}" + "".join(f"A{r},{r} 0 0,{i%2} {f(x0+s*(i+1))},{f(y)}" for i in range(n))
def skew(*p): return poly(*((x + (90-y)*.25, y) for x, y in p))

def invader(c):
    g = ["00100000100", "00010001000", "00111111100", "01111111110", "11111111111", "10111111101", "10100000101", "00011011000"]
    d = ""
    for r, row in enumerate(g):
        i = 0
        while i < 11:
            if row[i] == "1":
                j = i
                while j < 11 and row[j] == "1": j += 1
                d += rect(105+10*i, 50+10*r, 10*(j-i), 10.3); i = j
            else: i += 1
    return [F(d), F(rect(135, 80, 10, 10) + rect(175, 80, 10, 10), c)]
def gear(c):
    return [F(disc(160, 90, 37))] + [S(spoke(160, 90, 30, 51, 45*i), INK, 17) for i in range(8)] + [F(disc(160, 90, 21), PANEL), F(disc(160, 90, 11), c)]
def eq(c):
    top, bot, col = "", "", (3, 5, 2, 4)
    for i, n in enumerate(col):
        for k in range(n):
            r = rect(100+32*i, 122-18*k, 24, 11)
            if k == n-1: top += r
            else: bot += r
    return [F(bot), F(top, c)]
def heart(c):
    t, b = (64, 48, 48, 60, 48, 48, 64), (92, 110, 124, 138, 124, 110, 92)
    r = [rect(100+18*i, t[i], 12, b[i]-t[i]) for i in range(7)]
    return [F("".join(r[:3] + r[4:])), F(r[3], c)]

def star(cx, cy, r0, r1, n): return poly(*(at(cx, cy, r0 if i % 2 == 0 else r1, -90 + 180*i/n) for i in range(2*n)))
def drop(cx, y, h):  # sivri ucu (cx, y) olan damla
    k = h/104; r = 36*k
    return f"M{f(cx)},{f(y)}A{f(78*k)},{f(78*k)} 0 0,1 {f(cx+r)},{f(y+68*k)}A{f(r)},{f(r)} 0 1,1 {f(cx-r)},{f(y+68*k)}A{f(78*k)},{f(78*k)} 0 0,1 {f(cx)},{f(y)}Z"
def cloud(dx, dy, k=1):
    d = lambda x, y, r: disc(160+dx+x*k, 90+dy+y*k, r*k)
    return d(-30, 10, 24) + d(2, -6, 33) + d(34, 12, 22) + rect(160+dx-30*k, 90+dy+4*k, 64*k, 30*k)
def flat(cx, cy, w, h): return poly((cx, cy-h), (cx+w, cy), (cx, cy+h), (cx-w, cy))
def mirror(p): return p + [(320-x, y) for x, y in reversed(p)]
def house(): return poly((160, 40), (216, 88), (200, 88), (200, 138), (120, 138), (120, 88), (104, 88))

SET = [
 # ad, renk, paketler, parçalar
 ("netflix", "#D8232A", ["com.netflix.ninja", "com.netflix.mediaclient"], lambda c: [
    F(rect(122, 42, 20, 96)), F(rect(178, 42, 20, 96)), F(poly((122, 42), (142, 42), (198, 138), (178, 138)), c)]),
 ("youtube", "#E1261C", ["com.google.android.youtube.tv", "com.google.android.youtube", "com.teamsmart.videomanager.tv"], lambda c: [
    S(rect(94, 48, 132, 84, 20)), F(play(160, 90, 42), c)]),
 ("primevideo", "#1684D9", ["com.amazon.amazonvideo.livingroom", "com.amazon.avod.thirdpartyclient"], lambda c: [
    F(play(160, 72, 56)), S(arc(160, 44, 88, 142, 38), c)]),
 ("disneyplus", "#1E50C8", ["com.disney.disneyplus"], lambda c: [
    S(arc(146, 126, 78, 190, 338)), F(rect(206, 105, 12, 42) , c), F(rect(191, 120, 42, 12), c)]),
 ("appletv", "#8E8C86", ["com.apple.atve.androidtv.appletv"], None),
 ("hbomax", "#5A3FE0", ["com.wbd.stream", "com.hbo.hbonow", "com.hbo.max.android.tv"], lambda c: [
    S(disc(160, 90, 39), INK, 18), F(disc(160, 90, 13), c)]),
 ("spotify", "#1FA653", ["com.spotify.tv.android", "com.spotify.music"], lambda c: [
    F(dots(160, 158, 104, 230, 310, 11, 5.6), c), F(dots(160, 158, 78, 233, 307, 8, 5.6)), F(dots(160, 158, 52, 238, 302, 5, 5.6))]),
 ("youtubemusic", "#E1261C", ["com.google.android.youtube.tvmusic", "com.google.android.apps.youtube.music"], lambda c: [
    F(disc(160, 90, 48)), S(disc(160, 90, 37), PANEL, 1.6), S(disc(160, 90, 29), PANEL, 1.6), F(disc(160, 90, 19), PANEL), F(play(160, 90, 20), c)]),
 ("plex", "#E5A00D", ["com.plexapp.android"], lambda c: [
    F(poly((134, 42), (160, 42), (190, 90), (160, 138), (134, 138), (164, 90)), c)]),
 ("kodi", "#1791C8", ["org.xbmc.kodi"], lambda c: [
    F(poly((160, 40), (182, 62), (160, 84), (138, 62))), F(poly((160, 96), (182, 118), (160, 140), (138, 118))),
    F(poly((132, 68), (154, 90), (132, 112), (110, 90))), F(poly((188, 68), (210, 90), (188, 112), (166, 90)), c)]),
 ("tivimate", "#1F8FD0", ["ar.tvplayer.tv"], lambda c: [
    F(rect(98, 48, 52, 18)), F(rect(158, 48, 64, 18)), F(rect(98, 81, 78, 18)), F(rect(184, 81, 38, 18)), F(rect(98, 114, 34, 18)), F(rect(140, 114, 82, 18)),
    F(rect(164, 36, 6, 108), PANEL), F(rect(165.5, 36, 3, 108), c), F(disc(167, 36, 6), c)]),
 ("stremio", "#7B5BD6", ["com.stremio.one"], lambda c: [
    S(poly((160, 40), (210, 90), (160, 140), (110, 90))), F(play(160, 90, 34), c)]),
 ("jellyfin", "#4A63D8", ["org.jellyfin.androidtv"], lambda c: [
    S(poly((160, 48), (208, 131), (112, 131))), F(poly((160, 84), (178, 115), (142, 115)), c)]),
 ("vlc", "#EE7A12", ["org.videolan.vlc"], lambda c: [
    F(poly((153, 40), (167, 40), (173, 60), (147, 60)), c), F(poly((144, 70), (176, 70), (182, 90), (138, 90)), c), F(poly((135, 100), (185, 100), (191, 120), (129, 120)), c), F(rect(112, 128, 96, 12))]),
 # Açılmış oynat işareti ve köşesinde alfa: bir yay, uçları çaprazlanan iki çizgi
 ("nuvioalpha", "#D9A21B", ["com.nuvio.tv.alpha"], lambda c: [
    S(poly((112, 52), (112, 128), (178, 90)), INK, 20), S('M216,37L198,60.5' + arc(190, 51, 12.4, 50, 310).replace('M', 'L', 1) + 'L216,65', c, 7.5)]),
 ("googleplay", "#1E9E5A", ["com.android.vending"], None),
 # --- film ve dizi
 ("hulu", "#1FB866", ["com.hulu.livingroomplus"], lambda c: [S(arc(160, 98, 28, 200, 360) + "L188,138", c, 20), F(rect(122, 42, 20, 96))]),
 ("paramountplus", "#1C6FE0", ["com.cbs.ott", "com.cbs.ca"], lambda c: [F(poly((160, 72), (212, 138), (108, 138))), F(dots(160, 120, 74, 200, 340, 9, 5.8), c)]),
 ("peacock", "#D9A514", ["com.peacocktv.peacockandroid"], lambda c: [S("".join(spoke(160, 132, 32, 88, a) for a in (-150, -120, -90, -30))), S(spoke(160, 132, 32, 88, -60), c), F(disc(160, 130, 13))]),
 ("crunchyroll", "#EE7A1C", ["com.crunchyroll.crunchyroid"], lambda c: [F(disc(160, 90, 49)), F(disc(170, 84, 36), PANEL), F(disc(177, 82, 22), c)]),
 ("mubi", "#1C9C8C", ["com.mubi"], lambda c: [F("".join(disc(x, y, 13) for x in (128, 160) for y in (57, 90, 123))), F(disc(192, 90, 13), c)]),
 ("discoveryplus", "#2B6BE0", ["com.discovery.discoveryplus.mobile", "com.discovery.dplay"], lambda c: [F(sector(156, 90, 48, 90, 270)), F(sector(164, 90, 48, -90, 90), c)]),
 ("tubi", "#7A3FE0", ["com.tubitv"], lambda c: [S("M124,46L124,98" + arc(160, 98, 36, 180, 0).replace("M", "L", 1) + "L196,46", INK, 20), F(disc(160, 62, 15), c)]),
 ("plutotv", "#DDB91A", ["tv.pluto.android"], lambda c: [F(disc(152, 96, 42)), F(disc(200, 56, 23), PANEL), F(disc(200, 56, 15), c)]),
 ("rokuchannel", "#7B3FC4", ["com.roku.web.trc"], lambda c: [F(rect(142, 42, 36, 96, 6)), F(rect(112, 72, 96, 36, 6)), F(disc(160, 90, 13), c)]),
 ("curiositystream", "#E59A1A", ["com.curiosity.curiositystream.androidtv"], lambda c: [S(arc(160, 68, 24, 180, 405) + "L160,105L160,114", INK, 14), F(disc(160, 131, 9), c)]),
 ("criterion", "#C9A227", ["com.criterionchannel"], lambda c: [S(arc(156, 88, 36, 75, 345), INK, 26), S(arc(163, 94, 36, 0, 60), c, 26)]),
 ("shudder", "#D3202A", ["com.dramafever.shudder"], lambda c: [F(rect(110, 42, 100, 96, 5)), S(line((172, 34), (146, 82), (174, 98), (148, 146)), PANEL, 25), S(line((170, 42), (146, 82), (174, 98), (150, 138)), c, 11)]),
 ("britbox", "#D8285A", ["com.britbox.tv"], lambda c: [F(sector(160, 92, 40, 180, 360)), F(rect(120, 98, 80, 12), c), F(rect(100, 116, 120, 14, 7))]),
 ("viki", "#1C86E0", ["com.viki.android"], lambda c: [F(rect(98, 46, 124, 88, 12)), F(rect(118, 88, 84, 10), PANEL), F(rect(134, 107, 52, 10), c)]),
 ("vimeo", "#1899C4", ["com.vimeo.android.videoapp"], lambda c: [F(poly((184, 46), (208, 46), (172, 134), (160, 104.7)), c), F(poly((112, 46), (136, 46), (172, 134), (148, 134)))]),
 ("dailymotion", "#1684D9", ["com.dailymotion.dailymotion"], lambda c: [S(disc(149, 104, 27), INK, 14), F(rect(190, 42, 14, 96), c)]),
 ("rakutentv", "#C81E2A", ["tv.wuaki.apptv"], lambda c: [F(rect(96, 50, 84, 80, 6)), F(rect(180, 50, 44, 80, 6) + rect(180, 50, 10, 80), c), F(disc(180, 50, 14) + disc(180, 130, 14), PANEL), F("".join(rect(176.5, 69+12*i, 7, 7) for i in range(4)), PANEL)]),
 ("youtubekids", "#E1261C", ["com.google.android.youtube.tvkids"], lambda c: [F(rect(102, 46, 116, 88, 30)), F(disc(138, 78, 8) + disc(182, 78, 8), PANEL), S(arc(160, 86, 26, 155, 25), c, 11)]),
 ("ted", "#E02B1E", ["com.ted.android.tv"], lambda c: [F(ell(160, 124, 58, 13), c), F(disc(160, 53, 13)), F(rect(145, 72, 30, 52, 10))]),
 # --- canlı ve spor
 ("twitch", "#8A4FE8", ["tv.twitch.android.app"], lambda c: [S(poly((118, 48), (202, 48), (202, 100), (182, 120), (162, 120), (146, 136), (146, 120), (118, 120))), F(rect(149, 68, 11, 28) + rect(175, 68, 11, 28), c)]),
 ("dazn", "#C9C31A", ["com.dazn"], lambda c: [S(line((118, 72), (118, 48), (202, 48), (202, 72)) + line((118, 108), (118, 132), (202, 132), (202, 108))), F(poly((112, 76), (136, 90), (112, 104)) + poly((208, 76), (184, 90), (208, 104)), c)]),
 ("espn", "#D3202A", ["com.espn.score_center"], lambda c: [F(skew((114, 42), (206, 42), (206, 62), (114, 62)), c), F(skew((114, 69), (206, 69), (206, 89), (136, 89), (136, 118), (206, 118), (206, 138), (114, 138)))]),
 ("nba", "#E2701C", ["com.nbaimd.gametime.nba2011"], lambda c: [F(disc(160, 57, 20), c), F(rect(110, 84, 100, 12)), S("".join(line((160+d, 96), (160+d*.55, 138)) for d in (-38, -13, 13, 38)), INK, 7)]),
 ("nfl", "#C8202C", ["com.gotv.nflgamecenter.us.lite"], lambda c: [S(line((116, 42), (116, 96), (204, 96), (204, 42))), F(rect(154, 100, 12, 38)), F(lens(160, 62, 27, 30), c)]),
 ("mlb", "#D3202A", ["com.bamnetworks.mobile.android.gameday.atbat"], lambda c: [S(disc(160, 90, 43)), S(arc(108, 90, 34, -40, 40) + arc(212, 90, 34, 140, 220), c, 8)]),
 ("formula1", "#E1261C", ["com.formulaone.production"], lambda c: [F("".join(rect(94+28*i, 54, 20, 72, 6) for i in range(5))), F("".join(disc(104+28*i, 76, 6.5) for i in range(5)), PANEL), F("".join(disc(104+28*i, 104, 6.5) for i in range(5)), c)]),
 ("motogp", "#D3202A", ["com.dorna.officialmotogp"], lambda c: [S("M192,54L138,54A18,18 0 0,0 138,90L182,90A18,18 0 0,1 182,126L104,126", INK, 17), F(disc(212, 54, 13), c)]),
 ("ufc", "#D3202A", ["com.neulion.smartphone.ufc.android"], lambda c: [S(ngon(160, 90, 48, 8, 22.5)), F(ngon(160, 90, 24, 8, 22.5), c)]),
 ("fifaplus", "#1FA653", ["com.fifa.plus.android"], lambda c: [S(rect(98, 48, 124, 84)), S(line((160, 48), (160, 132)), INK, 8), F(disc(160, 90, 25), PANEL), F(disc(160, 90, 17), c)]),
 ("bloomberg", "#E8901A", ["com.bloomberg.btva"], lambda c: [F(rect(112, 86, 24, 38) + rect(121, 72, 6, 66) + rect(148, 66, 24, 42) + rect(157, 54, 6, 68)), F(rect(184, 52, 24, 40) + rect(193, 40, 6, 66), c)]),
 ("cnn", "#CC1F1F", ["com.cnn.mobile.android.tv"], lambda c: [F(rect(141, 36, 38, 42, 19)), F(rect(128, 84, 64, 26, 3), c), F(rect(151, 116, 18, 30, 3))]),
 # --- müzik
 ("tidal", "#2AA6B8", ["com.aspiro.tidal"], lambda c: [F(disc(160, 58, 17), c), S(wave(100), INK, 11), S(wave(126), INK, 11)]),
 ("deezer", "#9A3FE0", ["deezer.android.tv", "deezer.android.app"], heart),
 ("qobuz", "#2D7FD0", ["com.qobuz.music"], lambda c: [F(disc(150, 94, 45)), F(disc(150, 94, 14), PANEL), S(line((212, 50), (176, 108)), PANEL, 20), S(line((212, 50), (176, 108)), c, 9), F(disc(211, 51, 10), c)]),
 ("soundcloud", "#EE6A1C", ["com.soundcloud.android"], lambda c: [F("".join(rect(98+15*i, t, 8, 130-t) for i, t in enumerate((102, 86, 74, 60)))), F("M158,130L158,56A34,34 0 0,1 204,84A23,23 0 0,1 204,130Z", c)]),
 ("amazonmusic", "#1FA6C4", ["com.amazon.music.tv"], eq),
 ("pandora", "#2B7FE8", ["com.pandora.android.atv"], lambda c: [F(rect(118, 88, 84, 50, 4)), S(line((120, 82), (96, 58)) + line((200, 82), (224, 58)), INK, 11), F(disc(160, 62, 16), c)]),
 ("tunein", "#1C9C8C", ["tunein.player"], lambda c: [S(rect(106, 72, 76, 60)), F(rect(156, 34, 72, 64), PANEL), F(rect(163, 44, 53, 47), c)]),
 ("plexamp", "#E5A00D", ["tv.plex.labs.plexamp"], lambda c: [F("".join(rect(108+s, 42+21*i, 64, 12) for i, s in ((0, 0), (1, 20), (3, 20), (4, 0)))), F(rect(148, 84, 64, 12), c)]),
 # --- oynatıcı ve arşiv
 ("emby", "#3FA64A", ["tv.emby.embyatv", "com.mb.android"], lambda c: [S(line((156, 40), (112, 84), (156, 128)), INK, 14), S(line((164, 52), (208, 96), (164, 140)), INK, 14), F(dia(160, 90, 18), c)]),
 ("mxplayer", "#2B7FE8", ["com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro", "com.mxtech.videoplayer.television"], lambda c: [S(arc(160, 90, 43, 40, 260)), S(arc(160, 90, 43, -90, 30), c), F(play(160, 90, 40))]),
 ("nova", "#1C8FD8", ["org.courville.nova"], lambda c: [F(rect(106, 44, 108, 92, 5)), F("".join(rect(x, 53+21.3*i, 11, 10) for x in (113, 196) for i in range(4)), PANEL), F(rect(133, 53, 54, 74), c)]),
 ("trakt", "#C42B8C", ["tv.trakt.trakt"], lambda c: [S(rect(114, 50, 84, 84, 14)), S(line((136, 84), (160, 108), (218, 44)), PANEL, 27), S(line((136, 84), (160, 108), (214, 48)), c, 13)]),
 ("justwatch", "#E0AE14", ["com.justwatch.justwatch"], lambda c: [F("".join(play(x, y, 27) for x, y in ((126, 58), (126, 90), (126, 122), (156, 74), (156, 106)))), F(play(186, 90, 27), c)]),
 # --- oyun
 ("steamlink", "#2B7FC4", ["com.valvesoftware.steamlink"], lambda c: [S(line((124, 116), (172, 82)), INK, 15), S(disc(188, 68, 21), INK, 13), F(disc(124, 116, 25), PANEL), F(disc(124, 116, 18), c)]),
 ("geforcenow", "#6FA81C", ["com.nvidia.tegrazone3"], lambda c: [S(lens(160, 90, 62, 66)), F(disc(160, 90, 18), c)]),
 ("moonlight", "#4A78D8", ["com.limelight"], lambda c: [F(disc(160, 90, 49)), F(sector(160, 90, 49, -90, -45), c), S("".join(line(at(160, 90, 52, a), at(160, 90, 52, a+180)) for a in (0, 45, 90, 135)), PANEL, 6)]),
 ("luna", "#8A3FE8", ["com.amazon.spiderpork"], lambda c: [S(poly((160, 56), (202, 124), (118, 124)), INK, 11), F(disc(118, 122, 16) + disc(202, 122, 16)), F(disc(160, 56, 23), PANEL), F(disc(160, 56, 16), c)]),
 ("retroarch", "#3FA64A", ["com.retroarch"], invader),
 ("playgames", "#1E9E5A", ["com.google.android.play.games"], lambda c: [F(rect(96, 56, 128, 68, 34)), F(rect(115, 85.5, 32, 9) + rect(126.5, 74, 9, 32), PANEL), F(disc(189, 90, 13), c)]),
 # --- araçlar
 ("cxexplorer", "#1C8FD8", ["com.cxinventor.file.explorer"], lambda c: [F(rect(160, 44, 44, 22), c), F(rect(106, 54, 46, 40, 6)), F(rect(106, 73, 108, 62, 6))]),
 ("aerialviews", "#E08A3C", ["com.neilturner.aerialviews"], lambda c: [F(sector(160, 86, 42, 180, 360), c), F(rect(100, 93, 120, 11) + rect(116, 111, 88, 11) + rect(134, 129, 52, 11))]),
 ("projectivy", "#EE7A1C", ["com.spocky.projengmenu"], lambda c: [F(rect(94, 64, 72, 52, 8) + rect(164, 80, 12, 20)), F(rect(106, 115, 12, 10) + rect(142, 115, 12, 10)), F("".join(rect(106, 77+11*i, 26, 5) for i in range(3)), PANEL), F(poly((183, 81), (228, 50), (228, 130), (183, 99)), c)]),
 ("sendfiles", "#1FA6B8", ["com.yablio.sendfilestotv", "com.wisdomlogix.send.files.tv.fileshare"], lambda c: [F(arrow(130, 42, 126, -1)), F(arrow(190, 138, 54, 1), c)]),
 ("downloader", "#EE7A1C", ["com.esaba.downloader"], lambda c: [S(line((108, 100), (108, 132), (212, 132), (212, 100))), F(arrow(160, 116, 42, 1), c)]),
 ("xplore", "#D9A21B", ["com.lonelycatgames.Xplore"], lambda c: [F(rect(100, 44, 56, 92, 5) + rect(164, 44, 56, 92, 5)), F("".join(rect(110, 56+18*i, 36, 8) for i in range(4)) + rect(174, 56, 36, 8) + rect(174, 110, 36, 8), PANEL), F(rect(174, 74, 36, 26), c)]),
 ("localsend", "#1C9C8C", ["org.localsend.localsend_app"], lambda c: [S("".join(arc(160, 90, 43, a-14, a+14) for a in range(0, 360, 45))), F(disc(160, 90, 21), c)]),
 ("buttonmapper", "#1C8FD8", ["flar2.homebutton"], lambda c: [F(rect(112, 42, 44, 44, 5) + rect(164, 42, 44, 44, 5) + rect(112, 94, 44, 44, 5)), F(disc(186, 116, 22), c)]),
 ("ayarlar", "#2AA6A0", ["com.android.tv.settings"], gear),
 ("tvbro", "#2B7FE8", ["com.phlox.tvwebbrowser"], lambda c: [S(ell(160, 90, 19, 43), INK, 8), S(line((117, 90), (203, 90)), c, 11), S(disc(160, 90, 43))]),
 ("speedtest", "#D3202A", ["com.rma.speedtesttv"], lambda c: [S(arc(160, 116, 60, 180, 360), INK, 14), S(line((160, 116), (188, 76)), c, 10), F(disc(160, 116, 12), c)]),
 ("immich", "#E0A81C", ["nl.giejay.android.tv.immich"], lambda c: [F("".join(disc(*at(160, 93, 34, -90+72*i), 17) for i in (0, 2, 3, 4))), F(disc(*at(160, 93, 34, -18), 17), c)]),
 ("airscreen", "#1C9C8C", ["com.ionitech.airscreen"], lambda c: [S(line((126, 120), (104, 120), (104, 50), (216, 50), (216, 120), (194, 120))), F(poly((160, 92), (190, 138), (130, 138)), c)]),
 ("fdroid", "#1C78C8", ["org.fdroid.fdroid"], lambda c: [S(line((134, 40), (146, 58)) + line((186, 40), (174, 58)), INK, 7), F(sector(160, 86, 38, 180, 360)), F(disc(145, 72, 5) + disc(175, 72, 5), PANEL), F(rect(122, 93, 76, 45, 5), c)]),
 ("miracast", "#2B8FE0", ["com.xiaomi.mitv.smartshare"], lambda c: [S(line((104, 70), (104, 50), (216, 50), (216, 130), (166, 130))), F(sector(98, 136, 17, -90, 0), c), S(arc(98, 136, 30, -90, 0) + arc(98, 136, 50, -90, 0), c, 10)]),
 # --- ikinci grup: film ve dizi
 ("acorntv", "#B8742A", ["com.acorntv.androidtv"], lambda c: [F(rect(155, 36, 10, 16)), F(sector(160, 86, 40, 180, 360)), F("M126,93L194,93A62,62 0 0,1 160,140A62,62 0 0,1 126,93Z", c)]),
 ("amcplus", "#1C9C8C", ["com.amcplus.amcandroidtv"], lambda c: [S(line((178, 50), (112, 50), (112, 132), (206, 132), (206, 84))), F(rect(200, 34, 12, 36) + rect(188, 46, 36, 12), c)]),
 ("angelstudios", "#C98A4B", ["com.angel.tv"], lambda c: [S(ell(160, 50, 24, 9), c, 8), F("".join(rect(98+13*i, 72+20*i, 54-13*i, 13) + rect(168, 72+20*i, 54-13*i, 13) for i in range(3)))]),
 ("dropout", "#D9B51A", ["com.collegehumor.chdropout"], lambda c: [F(flat(160, 74, 62, 30)), F(poly((126, 98), (160, 114), (194, 98), (194, 122), (160, 138), (126, 122))), F(rect(207, 84, 9, 34) + disc(211.5, 122, 9), c)]),
 ("nebula", "#5A6FE0", ["tv.standard.nebula"], lambda c: [S(arc(160, 90, 46, -20, 130) + arc(160, 90, 46, 160, 310)), F(star(160, 92, 29, 12, 5), c)]),
 ("hidive", "#1899C4", ["com.twentyfouri.androidtv.hidive"], lambda c: [S(rect(98, 62, 92, 56, 24)), F(poly((130, 124), (144, 98), (158, 124)), PANEL), S(line((130, 120), (144, 100), (158, 120)), INK, 9), S("M172,140L196,140A14,14 0 0,0 210,126L210,40", c, 12)]),
 ("bilibili", "#1FA6D8", ["com.bstar.intl.tv"], lambda c: [S(line((134, 36), (148, 52)) + line((186, 36), (172, 52)), INK, 10), S(rect(108, 58, 104, 74, 16)), S(line((132, 98), (148, 90)) + line((188, 98), (172, 90)), c, 10)]),
 ("iqiyi", "#1FA653", ["com.iqiyi.i18n.tv"], lambda c: [S(disc(156, 86, 39), INK, 15), S(line((172, 102), (204, 134)), PANEL, 27), S(line((172, 102), (204, 134)), c, 14)]),
 ("viu", "#E0A514", ["com.viu.tv"], lambda c: [S(disc(160, 90, 43)), S(line((148, 66), (174, 90), (148, 114)), c, 13)]),
 ("wetv", "#EE7A1C", ["com.tencent.qqlivei18n"], lambda c: [F(play(136, 90, 92)), F(play(184, 90, 72), PANEL), F(play(188, 90, 52), c)]),
 ("skyshowtime", "#8A3FC4", ["com.skyshowtime.skyshowtime.google"], lambda c: [F(rect(138, 38, 44, 30, 7)), F(poly((146, 75), (174, 75), (208, 138), (112, 138)), c)]),
 ("starz", "#2AA6A0", ["com.bydeluxe.d3.android.program.starz"], lambda c: [F(star(160, 90, 53, 28, 8)), F(disc(160, 90, 14), c)]),
 ("magellantv", "#2B7FE8", ["com.abide.magellantv"], lambda c: [S(disc(160, 90, 44), INK, 11), F(poly((184, 66), (168, 98), (152, 82)), c), F(poly((136, 114), (168, 98), (152, 82)))]),
 ("sling", "#1C86D0", ["com.sling"], lambda c: [S(line((122, 44), (122, 74), (160, 100), (198, 74), (198, 44)), INK, 14), F(rect(153, 98, 14, 42)), F(disc(160, 62, 14), c)]),
 ("youtubetv", "#E1261C", ["com.google.android.youtube.tvunplugged"], lambda c: [F(rect(98, 42, 124, 74, 14)), F(rect(128, 126, 64, 11, 5)), F(play(160, 79, 42), c)]),
 ("shouttv", "#D3202A", ["com.shoutfactory.app"], lambda c: [F(poly((144, 40), (176, 40), (170, 108), (150, 108))), F(disc(160, 127, 12), c)]),
 ("rumble", "#5FA81C", ["com.rumble.battles"], lambda c: [S(line((94, 90), (120, 90), (134, 58), (150, 130), (168, 46), (182, 108), (190, 90), (204, 90)), INK, 10), F(disc(212, 90, 11), c)]),
 ("kick", "#3FB81C", ["com.kick.mobile"], lambda c: [F(rect(116, 42, 30, 96)), F(rect(152, 74, 20, 32) + rect(168, 58, 20, 26) + rect(168, 96, 20, 26) + rect(184, 42, 24, 26) + rect(184, 112, 24, 26), c)]),
 ("kanopy", "#D08A1C", ["com.kanopy.tvapp"], lambda c: [F(rect(155, 36, 10, 12)), F(sector(160, 90, 52, 180, 360)), S("M160,97L160,122" + arc(172, 122, 12, 180, 0).replace("M", "L", 1), c, 11)]),
 ("hoopla", "#1C86D0", ["com.hoopladigital.android"], lambda c: [S(ell(160, 57, 32, 11), INK, 10), S(ell(160, 88, 46, 13), INK, 10), S(ell(160, 122, 60, 14), c, 10)]),
 ("moviesanywhere", "#7A4FE0", ["com.moviesanywhere.goo"], lambda c: [F("M160,142L126,96A42,42 0 1,1 194,96Z"), F(disc(160, 73, 26), PANEL), F(play(160, 73, 28), c)]),
 ("fandangoathome", "#2B7FE8", ["air.com.vudu.air.DownloaderTablet"], lambda c: [F(house()), F(rect(133, 86, 54, 32, 3), c), F(disc(133, 102, 7) + disc(187, 102, 7))]),
 ("hallmark", "#8A4FC4", ["com.feeln.androidapp"], lambda c: [F(poly((112, 66), (138, 90), (160, 56), (182, 90), (208, 66), (200, 118), (120, 118))), F(rect(120, 125, 80, 12)), F(disc(110, 56, 8) + disc(160, 45, 8) + disc(210, 56, 8), c)]),
 ("history", "#C9971F", ["com.aetn.history.watch.androidtv"], lambda c: [F(rect(108, 42, 104, 14) + "".join(rect(120+31*i, 63, 18, 54) for i in range(3))), F(rect(108, 124, 104, 14), c)]),
 ("playkids", "#B83FC4", ["com.movile.playkids"], lambda c: [F(rect(112, 94, 44, 44, 4)), F(disc(186, 116, 22)), F(poly((160, 40), (187, 87), (133, 87)), c)]),
 ("nasa", "#D8402A", ["gov.nasa"], lambda c: [F("M160,34A74,74 0 0,1 178,108L142,108A74,74 0 0,1 160,34Z"), F(disc(160, 72, 9), PANEL), F(poly((134, 82), (134, 116), (116, 122)) + poly((186, 82), (186, 116), (204, 122))), F(poly((146, 115), (174, 115), (160, 146)), c)]),
 # --- haber ve spor
 ("euronews", "#2B7FD0", ["com.alteox.euronews"], lambda c: [F("".join(disc(*at(160, 90, 42, -90+30*i), 8.5) for i in range(12) if i != 2)), F(disc(*at(160, 90, 42, -30), 8.5), c)]),
 ("aljazeera", "#D0921C", ["net.aljazeera.english"], lambda c: [F(drop(160, 36, 106)), F(drop(160, 72, 64), PANEL), F(drop(160, 88, 42), c)]),
 ("dw", "#1C6FD0", ["dw.com.androidtv.live"], lambda c: [F(disc(134, 90, 38)), F(disc(188, 90, 44), PANEL), S(disc(188, 90, 32), c)]),
 ("nhl", "#D0202A", ["com.nhl.tv"], lambda c: [S(line((196, 40), (154, 128), (106, 128)), INK, 15), F(rect(174, 119, 44, 17, 6), c)]),
 ("uefatv", "#2B6BE0", ["com.uefa.uefatv.androidtv"], lambda c: [F(rect(132, 42, 56, 32) + sector(160, 73, 28, 0, 180) + rect(154, 98, 12, 22)), S(arc(133, 62, 16, 90, 270) + arc(187, 62, 16, -90, 90), INK, 8), F(rect(130, 125, 60, 13, 3), c)]),
 ("tennischannel", "#A8B81C", ["com.tennischannel.tceverywhere.amazon", "com.tennischannel.foxxum.amazon"], lambda c: [S(line((148, 44), (148, 106)) + line((122, 64), (174, 64)) + line((122, 86), (174, 86)), INK, 5), S(ell(148, 75, 28, 34), INK, 10), F(rect(142, 108, 12, 34)), F(disc(198, 116, 15), c)]),
 ("sofascore", "#2B6FE0", ["com.sofascore.results"], lambda c: [F(rect(94, 48, 132, 84, 9)), F(rect(122, 68, 11, 44), PANEL), S(rect(182, 72.5, 18, 35), PANEL, 9), F(disc(158, 78, 6.5) + disc(158, 102, 6.5), c)]),
 ("trillertv", "#D3202A", ["com.flipps.fitetv"], lambda c: [F(rect(104, 42, 18, 96, 4) + rect(198, 42, 18, 96, 4)), F(rect(128, 54, 64, 11) + rect(128, 106, 64, 11)), F(rect(128, 80, 64, 11), c)]),
 ("peloton", "#D3202A", ["com.onepeloton.callisto"], lambda c: [S(disc(160, 90, 25), INK, 13), S(line((178, 72), (201, 49)) + line((142, 108), (119, 131)), INK, 12), F(rect(184, 36, 38, 13, 3) + rect(98, 131, 38, 13, 3), c)]),
 # --- müzik ve radyo
 ("iheart", "#CC1F3A", ["com.clearchannel.iheartradio.tv"], lambda c: [F(poly((160, 54), (200, 94), (160, 136), (120, 94)) + disc(140, 74, 28.3) + disc(180, 74, 28.3)), S(arc(160, 86, 25, -48, 48) + arc(160, 86, 25, 132, 228), PANEL, 7), F(disc(160, 86, 11), c)]),
 ("radioparadise", "#D0921C", ["com.earthflare.android.radioparadisewidget.gpv2"], lambda c: [S("M116,100L116,88" + arc(160, 88, 44, 180, 360).replace("M", "L", 1) + "L204,100"), F(rect(106, 94, 26, 44, 9) + rect(188, 94, 26, 44, 9), c)]),
 ("somafm", "#D3302A", ["com.dgmltn.radiomg.somafm"], lambda c: [S(line((134, 140), (160, 72), (186, 140)) + line((146, 116), (174, 116)), INK, 10), S(arc(160, 60, 26, 145, 215) + arc(160, 60, 26, -35, 35) + arc(160, 60, 46, 145, 215) + arc(160, 60, 46, -35, 35), INK, 9), F(disc(160, 60, 12), c)]),
 ("symfonium", "#D8402A", ["app.symfonik.music.player"], lambda c: [S("".join(arc(160, 124, r, 188, 352) for r in (31, 50, 69)), INK, 12), F(disc(160, 121, 12), c)]),
 ("wiim", "#1FA68C", ["com.linkplay.wiimtv"], lambda c: [F(rect(124, 38, 72, 104, 10)), F(disc(160, 104, 25) + disc(160, 61, 10), PANEL), F(disc(160, 104, 15), c)]),
 ("podcastaddict", "#EE7A1C", ["com.bambuna.podcastaddict"], lambda c: [F(disc(160, 76, 13), c), S(arc(160, 76, 34, 125, 415), INK, 11), F(rect(151, 96, 18, 44, 9))]),
 ("karafun", "#C42B7C", ["com.recisio.kfandroid"], lambda c: [F(disc(186, 64, 26), c), F(poly((158, 74), (176, 92), (124, 140), (110, 126)))]),
 # --- oyun
 ("boosteroid", "#7A4FE0", ["com.boosteroidtv.streaming"], lambda c: [S(line((116, 104), (160, 72), (204, 104)) + line((116, 134), (160, 102), (204, 134)), INK, 15), S(line((116, 74), (160, 42), (204, 74)), c, 15)]),
 ("parsec", "#D3304A", ["tv.parsec.client"], lambda c: [F(poly((154, 38), (112, 62), (112, 112), (154, 136))), F(poly((166, 44), (208, 68), (208, 118), (166, 142)), c)]),
 ("betterxcloud", "#3F9E4A", ["com.redphx.betterxc"], lambda c: [S(line((118, 48), (150, 80)) + line((170, 100), (202, 132)) + line((118, 132), (150, 100)), INK, 20), S(line((170, 80), (202, 48)), c, 20)]),
 ("shadowpc", "#4A5FE0", ["com.blade.shadowcloudgaming"], lambda c: [F(disc(180, 98, 38), c), F(disc(146, 82, 47), PANEL), F(disc(146, 82, 40))]),
 ("ppsspp", "#2B86C4", ["org.ppsspp.ppsspp"], lambda c: [F(rect(90, 58, 140, 64, 30)), F(rect(126, 68, 68, 44, 3), c), F(disc(108, 90, 8) + disc(212, 90, 8), PANEL)]),
 ("dolphin", "#1C93D0", ["org.dolphinemu.dolphinemu"], lambda c: [F("M122,108A76,76 0 0,1 190,40A96,96 0 0,0 194,108Z"), S(wave(128), c, 12)]),
 ("lemuroid", "#1FA653", ["com.swordfish.lemuroid"], lambda c: [F(disc(160, 94, 44) + disc(124, 56, 16) + disc(196, 56, 16)), F(disc(142, 90, 15) + disc(178, 90, 15), PANEL), F(disc(142, 90, 7.5) + disc(178, 90, 7.5), c)]),
 ("esde", "#C81E2A", ["org.es_de.frontend"], lambda c: [F(disc(160, 57, 18) + disc(127, 90, 18) + disc(160, 123, 18)), F(disc(193, 90, 18), c)]),
 ("launchbox", "#2B7FE8", ["com.unbrokensoftware.launchbox"], lambda c: [F(flat(160, 62, 46, 25), c), F(poly((112, 70), (156, 94), (156, 144), (112, 120)) + poly((208, 70), (164, 94), (164, 144), (208, 120)))]),
 ("epsxe", "#2B86C4", ["com.epsxe.ePSXe"], lambda c: [F(poly((118, 40), (202, 40), (202, 122), (188, 138), (118, 138))), F("".join(rect(132+16*i, 48, 9, 16) for i in range(4)), PANEL), F(rect(130, 78, 60, 34, 3), c)]),
 ("crossyroad", "#D3302A", ["com.yodo1.crossyroad"], lambda c: [F(rect(140, 54, 44, 30) + rect(116, 84, 68, 34) + rect(134, 118, 10, 20) + rect(160, 118, 10, 20)), F(rect(166, 62, 9, 9), PANEL), F(rect(150, 38, 24, 16) + rect(184, 70, 16, 12), c)]),
 ("pacman256", "#E0B414", ["eu.bandainamcoent.pacman256"], lambda c: [F(sector(146, 90, 48, 36, 324)), F(disc(180, 90, 8) + disc(206, 90, 8), c)]),
 ("clonehero", "#8A4FD8", ["com.srylain.CloneHero"], lambda c: [F(poly((138, 42), (182, 42), (214, 138), (106, 138))), S(line((152, 40), (138, 140)) + line((168, 40), (182, 140)), PANEL, 6), F(ell(160, 112, 21, 11), PANEL), F(ell(160, 112, 15, 7.5), c)]),
 # --- oynatıcı ve canlı yayın
 ("mpv", "#8A3F9E", ["is.xyz.mpv"], lambda c: [F(disc(160, 90, 50)), F(disc(164, 86, 38), PANEL), F(disc(166, 88, 28)), F(play(166, 88, 27), c)]),
 ("justplayer", "#2FB46A", ["com.brouken.player"], lambda c: [F(play(152, 90, 80), c), S(play(152, 90, 80), c, 16)]),
 ("moonfin", "#4A8FE0", ["org.moonfin.androidtv"], lambda c: [F(disc(154, 90, 49)), F(disc(176, 76, 41), PANEL), F(poly((168, 104), (196, 60), (204, 104)), c)]),
 ("cloudstream", "#2B6FE0", ["com.lagradost.cloudstream3"], lambda c: [F(cloud(-2, -18)), F(rect(126, 114, 11, 18) + rect(154.5, 114, 11, 28) + rect(183, 114, 11, 18), c)]),
 ("newpipe", "#D3202A", ["org.schabi.newpipe"], lambda c: [S("M112,66L148,66A34,34 0 0,1 182,100L182,126", INK, 30), F(rect(98, 44, 13, 44, 3) + rect(160, 126, 44, 13, 3), c)]),
 ("hdhomerun", "#5FA82C", ["com.silicondust.view"], lambda c: [S(line((152, 96), (116, 40)) + line((168, 96), (204, 40)), INK, 9), F(rect(102, 94, 116, 42, 8)), F(disc(196, 115, 9), c)]),
 ("channels", "#2AA6B8", ["com.getchannels.dvr.app"], lambda c: [F("".join(rect(98+26*i, 46, 20, 88) for i in range(5) if i != 3)), F(rect(176, 46, 20, 88), c)]),
 ("livechannels", "#2B8FD8", ["com.google.android.tv"], lambda c: [F(rect(100, 48, 120, 76, 12) + rect(118, 122, 12, 16) + rect(190, 122, 12, 16)), F(rect(112, 60, 70, 52, 8), PANEL), F(disc(201, 73, 9), c), F(rect(194, 92, 14, 6) + rect(194, 103, 14, 6), PANEL)]),
 ("synologyphotos", "#E0644A", ["com.synology.projectkailash"], lambda c: [S("".join(disc(*at(160, 90, 28, -90+60*i), 17) for i in range(6) if i != 1), INK, 7), S(disc(*at(160, 90, 28, -30), 17), c, 7)]),
 # --- dosya ve mağaza
 ("solidexplorer", "#2B86D8", ["pl.solidexplorer2"], lambda c: [F(rect(114, 40, 92, 28, 4) + rect(114, 76, 92, 28, 4) + rect(114, 112, 92, 28, 4)), F(rect(146, 50, 28, 8, 4) + rect(146, 122, 28, 8, 4), PANEL), F(rect(146, 86, 28, 8, 4), c)]),
 ("totalcommander", "#2B5FC4", ["com.ghisler.android.TotalCommander"], lambda c: [F(poly((112, 42), (192, 42), (208, 58), (208, 138), (112, 138))), F(rect(134, 42, 46, 30), PANEL), F(rect(160, 46, 11, 22)), F(rect(128, 88, 64, 50), c)]),
 ("apkmirror", "#EE6A1C", ["com.apkmirror.helper.prod"], lambda c: [F(poly((160, 36), (204, 82), (116, 82))), F(poly((160, 144), (204, 98), (116, 98)), c)]),
 ("aurorastore", "#6A5FD8", ["com.aurora.store"], lambda c: [S(arc(160, 66, 20, 180, 360), INK, 9), F(poly((112, 66), (208, 66), (200, 138), (120, 138))), S(arc(160, 86, 20, 180, 0), c, 9)]),
 ("aptoide", "#EE5A1C", ["cm.aptoidetv.pt"], lambda c: [F(rect(113, 43, 94, 94, 24)), F(poly((144, 62), (160, 62), (184, 90), (160, 118), (144, 118), (168, 90)), c)]),
 ("obtainium", "#7A4FD8", ["dev.imranr.obtainium.fdroid"], lambda c: [F(poly((134, 46), (186, 46), (216, 76), (104, 76))), F(poly((104, 83), (134, 83), (154, 136)) + poly((216, 83), (186, 83), (166, 136))), F(poly((142, 83), (178, 83), (160, 138)), c)]),
 # --- sistem ve ağ
 ("aida64", "#D3302A", ["com.finalwire.aida64"], lambda c: [F(rect(142, 36, 36, 80, 18) + disc(160, 118, 27)), F(rect(151, 45, 18, 70, 9) + disc(160, 118, 18), PANEL), F(rect(155, 72, 10, 40) + disc(160, 118, 12), c)]),
 ("cpuinfo", "#2AA6A0", ["com.kgurgul.cpuinfo"], lambda c: [F("".join(rect(133+18*i, 40, 9, 100) + rect(110, 63+18*i, 100, 9) for i in range(4))), F(rect(122, 52, 76, 76, 4), PANEL), F(rect(127, 57, 66, 66, 5)), F(rect(144, 74, 32, 32), c)]),
 ("analiti", "#C42B8C", ["com.analiti.fastest.android"], lambda c: [S("".join(arc(160, 128, r, 222, 318) for r in (36, 60, 84)), INK, 13), F(disc(160, 125, 13), c)]),
 ("iptools", "#EE8A1C", ["com.ddm.iptools"], lambda c: [F(rect(108, 42, 104, 96, 8)), F(rect(124, 78, 72, 46) + rect(142, 60, 36, 20), PANEL), F("".join(rect(131+14*i, 100, 7, 24) for i in range(4)) + rect(187, 100, 5, 24), c)]),
 ("drminfo", "#D9A81A", ["com.androidfung.drminfo"], lambda c: [S("M136,84L136,66" + arc(160, 66, 24, 180, 360).replace("M", "L", 1) + "L184,84"), F(rect(116, 82, 88, 58, 8)), F(disc(160, 105, 9) + rect(156, 108, 8, 18), c)]),
 ("sdmaid", "#1FA66A", ["eu.thedarken.sdm"], lambda c: [F(rect(154, 34, 12, 46)), F(poly((138, 80), (182, 80), (194, 104), (126, 104))), F("".join(rect(124+16*i, 110, 9, 32) for i in range(5)), c)]),
 ("tasker", "#EE8A1C", ["net.dinglisch.android.taskerm"], lambda c: [S(disc(160, 90, 45), INK, 11), F(poly((172, 54), (138, 96), (158, 96), (148, 126), (182, 84), (162, 84)), c)]),
 ("termux", "#1FA653", ["com.termux"], lambda c: [S(line((112, 56), (148, 90), (112, 124)), INK, 15), F(rect(160, 116, 52, 14), c)]),
 ("kdeconnect", "#1C93D8", ["org.kde.kdeconnect_tp"], lambda c: [F(rect(96, 46, 72, 54, 6) + rect(108, 108, 48, 11, 5)), F(rect(180, 66, 44, 72, 7), PANEL), F(rect(186, 62, 40, 76, 7)), F(rect(192, 72, 28, 50), PANEL), S(line((118, 73), (206, 97)), PANEL, 16), S(line((124, 73), (206, 97)), c, 8), F(disc(124, 73, 9) + disc(206, 97, 9), c)]),
 ("adbtv", "#1FA66A", ["com.cybercat.adbappcontrol.tv"], lambda c: [S(line((112, 72), (208, 112)) + line((208, 72), (112, 112)) + line((108, 92), (212, 92)) + line((112, 134), (160, 104), (208, 134)), INK, 8), F(ell(160, 102, 38, 46), PANEL), F(ell(160, 102, 31, 39)), F(rect(157, 60, 6, 84) + rect(120, 60, 80, 15), PANEL), F(sector(160, 66, 25, 180, 360), c)]),
 ("anydesk", "#E0402A", ["com.anydesk.anydeskandroid"], lambda c: [F(dia(136, 90, 40), c), F(poly((164, 50), (182, 50), (222, 90), (182, 130), (164, 130), (204, 90)))]),
 ("teamviewer", "#1C7FD8", ["com.teamviewer.quicksupport.market"], lambda c: [F(disc(160, 90, 49)), F(rect(147, 84, 26, 12) + poly((122, 90), (147, 72), (147, 108)) + poly((198, 90), (173, 72), (173, 108)), c)]),
 ("hyperion", "#C43FA0", ["com.abrenoch.hyperiongrabber"], lambda c: [F(rect(118, 62, 84, 56, 4)), F("".join(rect(122+28*i, 42, 20, 11) + rect(122+28*i, 127, 20, 11) for i in range(3)) + "".join(rect(x, 66+28*i, 11, 20) for x in (98, 211) for i in range(2)), c)]),
 ("hueessentials", "#D0921C", ["com.superthomaslab.hueessentials"], lambda c: [F(disc(160, 72, 34) + poly((134, 90), (186, 90), (176, 112), (144, 112)), c), F(rect(142, 118, 36, 9, 3) + rect(147, 132, 26, 9, 4))]),
 ("quickbars", "#1C9CC4", ["dev.trooped.tvquickbars"], lambda c: [F(rect(98, 46, 70, 88, 6)), F(rect(176, 46, 46, 88, 6), c), F("".join(rect(185, 60+18*i, 28, 8) for i in range(4)), PANEL)]),
 ("tvoverlay", "#1FA66A", ["com.tabdeveloper.tvoverlay"], lambda c: [F(rect(98, 44, 112, 80, 8)), F(rect(148, 80, 82, 60, 8), PANEL), F(rect(156, 88, 66, 46, 6), c)]),
 ("unifiprotect", "#1C7FE0", ["com.ubnt.unifi.protect"], lambda c: [F(rect(108, 46, 104, 18, 5)), F(sector(160, 71, 48, 0, 180)), F(disc(160, 92, 18), PANEL), F(disc(160, 92, 10), c)]),
 ("foldersync", "#4A5FE0", ["dk.tacit.android.foldersync.lite"], lambda c: [S(arc(160, 90, 38, 190, 330), INK, 13), F(poly((176, 78), (212, 78), (200, 46)), INK), S(arc(160, 90, 38, 10, 150), c, 13), F(poly((144, 102), (108, 102), (120, 134)), c)]),
 ("ftpserver", "#EE6A1C", ["net.xnano.android.ftpserver.tv"], lambda c: [F("".join(rect(104, 44+33*i, 112, 26, 5) for i in range(3))), F("".join(rect(148, 54+33*i, 54, 6) for i in range(3)), PANEL), F("".join(disc(122, 57+33*i, 6.5) for i in range(3)), c)]),
 ("dropbox", "#1C6FE8", ["com.dropbox.android"], lambda c: [F(flat(131, 58, 27, 18) + flat(189, 58, 27, 18) + flat(131, 96, 27, 18) + flat(189, 96, 27, 18)), F(flat(160, 124, 27, 18), c)]),
 ("seerr", "#6A4FE0", ["ca.devmesh.seerrtv"], lambda c: [F(rect(110, 40, 70, 100, 6)), F(disc(186, 114, 34), PANEL), F(rect(180, 90, 13, 48) + rect(162.5, 107.5, 48, 13), c)]),
 ("adguard", "#3F9E5A", ["com.adguard.android"], lambda c: [F("M160,38L206,52L206,86A62,62 0 0,1 160,142A62,62 0 0,1 114,86L114,52Z"), S(line((138, 86), (156, 104), (186, 70)), c, 13)]),
 # --- görsel, tarayıcı, hava
 ("galeri", "#D9A21B", ["com.android.gallery3d"], lambda c: [S(rect(104, 48, 112, 84, 6)), F(poly((112, 126), (142, 86), (162, 110), (178, 94), (208, 126))), F(disc(184, 72, 10), c)]),
 ("instagram", "#D0307C", ["com.instagram.airwave"], lambda c: [S(rect(118, 48, 84, 84, 24)), S(disc(160, 90, 18), INK, 11), F(disc(183, 67, 6.5), c)]),
 ("duckduckgo", "#EE7A1C", ["com.duckduckgo.mobile.android"], lambda c: [F(disc(146, 66, 27) + "M112,92L214,92A46,46 0 0,1 168,138L150,138A46,46 0 0,1 112,92Z"), F(disc(152, 60, 5.5), PANEL), F(poly((178, 56), (208, 68), (178, 80)), c)]),
 ("arcbrowser", "#7A4FD8", ["net.floatingpoint.android.arcturus"], lambda c: [F(rect(153, 66, 14, 44)), F(rect(108, 108, 104, 30, 8)), F(disc(160, 57, 20), c)]),
 ("weathernetwork", "#E0A814", ["com.pelmorex.WeatherEyeAndroid.tv"], lambda c: [F(disc(190, 70, 25), c), F(cloud(-10, 12, 1.12), PANEL), F(cloud(-10, 14, .95))]),
 ("yowindow", "#E08A1C", ["yo.app.free"], lambda c: [F(sector(166, 126, 36, 180, 360), c), S(line((160, 44), (160, 136)) + line((112, 84), (208, 84)), INK, 8), S(rect(112, 46, 96, 88, 4))]),
 ("myradar", "#D8402A", ["com.acmeaom.android.myradar"], lambda c: [F(sector(160, 90, 36, -80, -15), c), S(disc(160, 90, 45), INK, 11), F(disc(160, 90, 8)), S(arc(160, 90, 22, 20, 245), INK, 7)]),
 ("fotoo", "#2AA6A0", ["com.bo.fotoo"], lambda c: [F(rect(116, 38, 88, 104, 5)), F(rect(126, 48, 68, 64), c)]),
 ("earthcam", "#2B7FD0", ["com.earthcam.earthcamtv.android"], lambda c: [F(disc(160, 78, 41)), F(disc(160, 78, 23), PANEL), F(disc(160, 78, 13), c), F(poly((144, 124), (176, 124), (196, 142), (124, 142)))]),
 ("smugmug", "#6FA81C", ["com.snapwood.smugfolio"], lambda c: [F(disc(160, 90, 50)), F(disc(143, 74, 7) + disc(177, 74, 7), PANEL), F(sector(160, 92, 29, 0, 180), c)]),
]
# Kumandanın kendisi: tek parça gövde, tek halka. Cep radyosu T3 ile aynı oran.
def remote(c): return [F(rect(136, 38, 48, 104, 13)), S(disc(160, 66, 14), PANEL, 4), F(disc(160, 66, 5), c)]
def store(c):
    a, b, tip, mid = (116, 38), (116, 142), (208, 90), (158, 90)
    lo, hi = (173.7, 109.4), (173.7, 70.6)  # çapraz kesiklerin karşı kenara vardığı yer
    return [F(poly(a, tip, b)), F(poly(a, mid, b), c), S("M" + "L".join(f"{f(x)},{f(y)}" for x, y in ((110, 31), (182, 119))), PANEL, 7), S("M" + "L".join(f"{f(x)},{f(y)}" for x, y in ((110, 149), (182, 61))), PANEL, 7)]
SPECIAL = {"appletv": remote, "googleplay": store}
FACES = [(n, c, p, (SPECIAL.get(n) or g)(c)) for n, c, p, g in SET]

def svg(parts):
    b = "".join(f'<path d="{d}" fill="none" stroke="{c}" stroke-width="{w}" stroke-linejoin="round" stroke-linecap="butt"/>' if w else f'<path d="{d}" fill="{c}"/>' for d, c, w in parts)
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180"><path d="M0,0H320V180H0Z" fill="{PANEL}"/>{b}</svg>'
def kotlin():
    L = ["package com.suare.launcher.data", "", "// ikon/uret.py üretir; elle değiştirme.", "", "/** Bir parçanın yolu, rengi ve çizgi kalınlığı (0: dolu). Ölçüler 320 x 180 panele göredir. */",
         "class FacePart(val path: String, val color: Long, val stroke: Float)", "class Face(val accent: Long, val parts: List<FacePart>)", "", "object Faces {",
         f"    const val PANEL = 0xFF{PANEL[1:]}L", f"    const val INK = 0xFF{INK[1:]}L", ""]
    for n, c, _, ps in FACES:
        L.append(f"    private val {n} by lazy {{ Face(0xFF{c[1:]}L, listOf(")
        L += [f'        FacePart("{d}", 0xFF{k[1:]}L, {f(w)}f),' for d, k, w in ps]
        L.append("    )) }")
    L += ["", "    /** Takımdaki her ikonun ilk paket adı; ikon seçici bunları sıralar. */", "    val ALL = listOf(" + ", ".join(f'"{p[0]}"' for _, _, p, _ in FACES) + ")"]
    L += ["", "    fun of(pkg: String): Face? = when (pkg) {"]
    L += ["        " + ", ".join(f'"{x}"' for x in p) + f" -> {n}" for n, _, p, _ in FACES]
    L += ["        else -> null", "    }", "}", ""]
    return "\n".join(L)
if __name__ == "__main__":
    (ROOT / "svg").mkdir(exist_ok=True)
    for n, _, _, ps in FACES: (ROOT / "svg" / f"{n}.svg").write_text(svg(ps))
    (ROOT.parent / "app/src/main/java/com/suare/launcher/data/Faces.kt").write_text(kotlin())
