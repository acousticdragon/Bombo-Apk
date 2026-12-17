import argparse
import socket
import struct
import sys
import threading
import wave
from pathlib import Path


def play_pcm_portaudio(sample_rate: int):
    try:
        import sounddevice as sd
        import numpy as np
        return sd, np
    except ImportError:
        return None, None


def main():
    parser = argparse.ArgumentParser(description="Receptor UDP PCM 48kHz para BomboPad Pro")
    parser.add_argument("--port", type=int, default=9090, help="Puerto UDP de escucha (por defecto 9090)")
    parser.add_argument("--wav", type=str, default="grabacion_bombopad.wav", help="Archivo WAV donde guardar la toma")
    args = parser.parse_args()

    sr = 48000
    wav_path = Path(args.wav)
    sd, np = play_pcm_portaudio(sr)

    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.bind(("0.0.0.0", args.port))
    sock.settimeout(1.0)

    stop_event = threading.Event()
    frames_written = 0

    stream_out = None
    if sd is not None:
        try:
            stream_out = sd.OutputStream(samplerate=sr, channels=1, dtype="int16")
            stream_out.start()
            print(f"[OK] Salida en vivo activa por placa/DAW en {sr} Hz.")
        except Exception as exc:
            print(f"[Aviso] No se pudo abrir salida en vivo ({exc}); solo se grabará a WAV.")
            stream_out = None
    else:
        print("[Aviso] Instalá 'sounddevice' y 'numpy' si querés monitorear en vivo por los parlantes/DAW: pip install sounddevice numpy")

    print(f"Escuchando BomboPad Pro en UDP :{args.port} -> guardando en {wav_path.resolve()}")
    print("Presioná Ctrl+C para detener y cerrar el WAV limpio.")

    with wave.open(str(wav_path), "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sr)

        try:
            while not stop_event.is_set():
                try:
                    data, _ = sock.recvfrom(65535)
                except socket.timeout:
                    continue
                if len(data) < 10 or data[:4] != b"BPP1":
                    continue
                pcm_len = struct.unpack(">I", data[4:8])[0]
                pcm = data[8:8 + pcm_len]
                if len(pcm) < 2:
                    continue
                wf.writeframes(pcm)
                frames_written += len(pcm) // 2
                if stream_out is not None and np is not None:
                    arr = np.frombuffer(pcm, dtype="<i2").reshape(-1, 1)
                    stream_out.write(arr)
        except KeyboardInterrupt:
            pass
        finally:
            stop_event.set()
            sock.close()
            if stream_out is not None:
                try:
                    stream_out.stop()
                    stream_out.close()
                except Exception:
                    pass

    dur_sec = frames_written / float(sr)
    print(f"\nGrabación finalizada: {dur_sec:.2f} s ({frames_written} muestras) en {wav_path.resolve()}")


if __name__ == "__main__":
    main()
