#!/usr/bin/env python3
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[2]
REPOSITORY = ROOT / "app/src/main/java/com/royalplus/launcher/QuranMossadSelectionsRepository.kt"
SCREEN = ROOT / "app/src/main/java/com/royalplus/launcher/QuranMossadSelectionsScreen.kt"
QURAN_READER = ROOT / "app/src/main/java/com/royalplus/launcher/QuranReaderScreen.kt"
AUDIO_REPOSITORY = ROOT / "app/src/main/java/com/royalplus/launcher/QuranAudioRepository.kt"
QURAN_READER = ROOT / "app/src/main/java/com/royalplus/launcher/QuranReaderScreen.kt"

repository = REPOSITORY.read_text(encoding="utf-8")
screen = SCREEN.read_text(encoding="utf-8")
quran_reader = QURAN_READER.read_text(encoding="utf-8")
audio_repository = AUDIO_REPOSITORY.read_text(encoding="utf-8")
quran_reader = QURAN_READER.read_text(encoding="utf-8")

# Preserve the 17 existing selections and include the seven full-surah recordings
# published in Sheikh Abdulrahman Mossad's TVQuran collection.
assert len(re.findall(r'QuranMossadSelection\("', repository)) == 23
full_surahs = {
    "sajdah_full": "032.mp3",
    "muzzammil_full_official": "073.mp3",
    "naba_full": "078.mp3",
    "ala_full": "087.mp3",
    "ghashiya_full": "088.mp3",
    "adiyat_full": "100.mp3",
    "maun_full": "107.mp3",
}
for selection_id, filename in full_surahs.items():
    assert f'"{selection_id}"' in repository, f"Missing full recitation: {selection_id}"
    assert f"/download/recitations/372/303/{filename}" in repository, f"Missing verified audio URL: {filename}"

# Counts stay tied to the catalog so future additions cannot leave a stale 17-item label.
assert "QuranMossadSelectionsRepository.selections.size" in screen
assert "7 سور كاملة" in screen

assert "val fullSurahSelections = selections.filter" in repository
assert "fun fullSurahSelection(surahNumber: Int)" in repository
assert 'if (readerKey == "mossad")' in audio_repository
assert "QuranMossadSelectionsRepository.download(context, selection)" in audio_repository
assert "downloadedFile(context, readerKey, it)" in audio_repository
assert "chaptersToDownload = if (batchReader == \"mossad\")" in quran_reader
assert "QuranMossadSelectionsRepository.fullSurahSelection(it.number)" in quran_reader
assert "تنزيل السور الكاملة المتاحة لهذا القارئ" in quran_reader
assert "QuranMossadSelectionsRepository.selections.size" in quran_reader
assert "/ 17" not in quran_reader

# Downloaded audio must support proper pause/resume and protect the async prepare state.
assert "var isPreparing by remember" in screen
assert "MediaController.Builder(context.applicationContext, token)" in screen
assert "RoyalMusicPlaybackService::class.java" in screen
assert "active.pause()" in screen or "controller?.pause()" in screen
assert "active.play()" in screen or "controller?.play()" in screen
assert "MediaController.releaseFuture(future)" in screen
assert "onDispose" in screen
assert "player.stop()" not in screen and "player.release()" not in screen
# The Quran reader routes only Mossad audio through the same service; leaving the
# Quran screen releases its controller but does not stop the service-owned player.
assert "MediaController.Builder(context.applicationContext, token)" in quran_reader
assert 'if (selectedReader == "mossad") mossadController?.pause() else audioPlayer.pause()' in quran_reader
assert 'setMediaId("mossad:" + selection.id)' in quran_reader
assert "MediaController.releaseFuture(future)" in quran_reader
assert "mossadController?.stop()" in quran_reader
assert "mossadController?.setVolume(volume)" in quran_reader
assert "DisposableEffect(context.applicationContext, selectedReader)" in quran_reader
assert "onDispose" in quran_reader
assert "isPreparing = false" in screen
assert 'connection.contentType' in repository
assert 'setRequestProperty("Referer", "https://tvquran.com/")' in repository

print("Sheikh Abdulrahman Mossad audio catalog: 17 selections + 7 full surahs; playback and dynamic count guards passed.")
