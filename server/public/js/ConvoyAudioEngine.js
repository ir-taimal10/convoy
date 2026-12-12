/**
 * ConvoyAudioEngine.js
 * 
 * SOLID - Single Responsibility Principle (SRP):
 * Responsible strictly for audio processing:
 * 1. Web Audio API context management.
 * 2. Real-time 16kHz PCM 16-bit microphone capture and Base64 streaming.
 * 3. Ephemeral PCM audio decoding and jitter-buffered playback from Android Auto peers.
 * 4. Classic CB Radio sound effects (Start Chirp & Roger Beep).
 * 5. Audio level visualization for responsive HUD meters.
 */

export class ConvoyAudioEngine {
    constructor() {
        this.ctx = null;
        this.sampleRate = 16000;
        this.isTransmitting = false;
        this.mediaStream = null;
        this.recorderNode = null;
        this.sourceNode = null;
        this.muteGainNode = null;

        // Playback queue for jitter-free ephemeral audio streaming
        this.nextPlaybackTime = 0;
        this.activeSources = new Set();

        // Audio Analyser for VU Meter
        this.analyser = null;
        this.analyserData = null;

        // Callback for outgoing PCM audio packets
        this.onAudioPacketCallback = null;
        this.onVolumeLevelCallback = null;
    }

    initContext() {
        if (!this.ctx) {
            const AudioCtx = window.AudioContext || window.webkitAudioContext;
            this.ctx = new AudioCtx({ sampleRate: this.sampleRate });

            this.analyser = this.ctx.createAnalyser();
            this.analyser.fftSize = 64;
            this.analyserData = new Uint8Array(this.analyser.frequencyBinCount);
            this.analyser.connect(this.ctx.destination);
        }
        if (this.ctx.state === 'suspended') {
            this.ctx.resume();
        }
    }

    /**
     * Start Push-to-Talk (PTT) voice recording from microphone.
     */
    async startTransmission(onAudioChunk) {
        if (this.isTransmitting) return;
        this.initContext();

        this.onAudioPacketCallback = onAudioChunk;
        this.isTransmitting = true;

        // Play local high-pitch start chirp
        this.playStartChirp();

        try {
            if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
                throw new Error('SECURE_CONTEXT_REQUIRED');
            }

            this.mediaStream = await navigator.mediaDevices.getUserMedia({
                audio: {
                    channelCount: 1,
                    echoCancellation: true,
                    noiseSuppression: true,
                    autoGainControl: false
                }
            });

            const streamSampleRate = this.ctx.sampleRate;
            this.sourceNode = this.ctx.createMediaStreamSource(this.mediaStream);

            // Audio processor node for raw PCM samples (bufferSize = 2048 samples)
            const bufferSize = 2048;
            this.recorderNode = this.ctx.createScriptProcessor(bufferSize, 1, 1);

            this.recorderNode.onaudioprocess = (e) => {
                if (!this.isTransmitting) return;

                const inputData = e.inputBuffer.getChannelData(0);

                // Downsample to 16kHz with box-filter averaging, convert Float32 to Int16 PCM
                const pcm16 = this.downsampleAndEncodePCM(inputData, streamSampleRate, this.sampleRate);
                const base64Audio = this.arrayBufferToBase64(pcm16.buffer);

                if (this.onAudioPacketCallback) {
                    this.onAudioPacketCallback(base64Audio, false);
                }

                // Calculate RMS volume for VU meter
                let sum = 0;
                for (let i = 0; i < inputData.length; i++) {
                    sum += inputData[i] * inputData[i];
                }
                const rms = Math.sqrt(sum / inputData.length);
                if (this.onVolumeLevelCallback) {
                    this.onVolumeLevelCallback(Math.min(1.0, rms * 4));
                }
            };

            // Route through a zero-gain node so ScriptProcessor ticks without playing mic back to speakers
            this.muteGainNode = this.ctx.createGain();
            this.muteGainNode.gain.value = 0;
            this.sourceNode.connect(this.recorderNode);
            this.recorderNode.connect(this.muteGainNode);
            this.muteGainNode.connect(this.ctx.destination);
        } catch (err) {
            console.error('[AudioEngine] Microphone access error:', err);
            this.stopTransmission();
            throw err;
        }
    }

    /**
     * Stop Push-to-Talk voice transmission and emit end marker.
     */
    stopTransmission() {
        if (!this.isTransmitting) return;
        this.isTransmitting = false;

        // Stop tracks
        if (this.mediaStream) {
            this.mediaStream.getTracks().forEach(track => track.stop());
            this.mediaStream = null;
        }

        if (this.sourceNode) {
            this.sourceNode.disconnect();
            this.sourceNode = null;
        }

        if (this.recorderNode) {
            this.recorderNode.disconnect();
            this.recorderNode = null;
        }

        if (this.muteGainNode) {
            this.muteGainNode.disconnect();
            this.muteGainNode = null;
        }

        // Notify end of transmission
        if (this.onAudioPacketCallback) {
            this.onAudioPacketCallback('', true);
        }

        // Play classic Roger Beep
        this.playRogerBeep();

        if (this.onVolumeLevelCallback) {
            this.onVolumeLevelCallback(0);
        }
    }

    /**
     * Ephemerally play incoming raw PCM 16-bit Base64 audio chunk from peer.
     */
    playIncomingAudio(base64Audio, isEnd = false) {
        this.initContext();

        if (base64Audio && base64Audio.length > 0) {
            try {
                const binaryStr = atob(base64Audio);
                const len = binaryStr.length - (binaryStr.length % 2);
                if (len <= 0) return;

                const bytes = new Uint8Array(len);
                for (let i = 0; i < len; i++) {
                    bytes[i] = binaryStr.charCodeAt(i);
                }

                const int16Samples = new Int16Array(bytes.buffer);
                const sampleCount = int16Samples.length;

                // Create AudioBuffer at 16,000 Hz
                const audioBuffer = this.ctx.createBuffer(1, sampleCount, this.sampleRate);
                const channelData = audioBuffer.getChannelData(0);

                // Convert Int16 to Float32 [-1.0, 1.0]
                for (let i = 0; i < sampleCount; i++) {
                    channelData[i] = int16Samples[i] / 32768.0;
                }

                const source = this.ctx.createBufferSource();
                source.buffer = audioBuffer;

                if (this.analyser) {
                    source.connect(this.analyser);
                } else {
                    source.connect(this.ctx.destination);
                }

                const now = this.ctx.currentTime;
                // Add a 40ms jitter cushion when starting a fresh burst to prevent underrun clicks
                if (this.nextPlaybackTime < now) {
                    this.nextPlaybackTime = now + 0.04;
                }
                const startTime = this.nextPlaybackTime;
                source.start(startTime);
                this.nextPlaybackTime = startTime + audioBuffer.duration;

                this.activeSources.add(source);
                source.onended = () => {
                    this.activeSources.delete(source);
                };
            } catch (e) {
                console.error('[AudioEngine] Error decoding incoming audio:', e);
            }
        }

        if (isEnd) {
            // Peer finished talking -> play Roger Beep and reset jitter clock
            const delayMs = Math.max(0, (this.nextPlaybackTime - this.ctx.currentTime) * 1000);
            this.nextPlaybackTime = 0;
            setTimeout(() => {
                this.playRogerBeep();
            }, delayMs);
        }
    }

    /**
     * Classic High Pitch PTT Start Chirp (1200 Hz for 70ms)
     */
    playStartChirp() {
        this.initContext();
        try {
            const osc = this.ctx.createOscillator();
            const gain = this.ctx.createGain();
            osc.type = 'sine';
            osc.frequency.setValueAtTime(1200, this.ctx.currentTime);
            gain.gain.setValueAtTime(0.2, this.ctx.currentTime);
            gain.gain.exponentialRampToValueAtTime(0.001, this.ctx.currentTime + 0.07);

            osc.connect(gain);
            gain.connect(this.ctx.destination);
            osc.start();
            osc.stop(this.ctx.currentTime + 0.07);
        } catch (e) {}
    }

    /**
     * Classic 2-Tone CB Radio Roger Beep (1000 Hz -> 1400 Hz)
     */
    playRogerBeep() {
        this.initContext();
        try {
            const now = this.ctx.currentTime;
            
            // Tone 1: 1000 Hz for 65ms
            const osc1 = this.ctx.createOscillator();
            const gain1 = this.ctx.createGain();
            osc1.type = 'sine';
            osc1.frequency.setValueAtTime(1000, now);
            gain1.gain.setValueAtTime(0.2, now);
            gain1.gain.exponentialRampToValueAtTime(0.001, now + 0.065);
            osc1.connect(gain1);
            gain1.connect(this.ctx.destination);
            osc1.start(now);
            osc1.stop(now + 0.065);

            // Tone 2: 1400 Hz for 75ms
            const t2 = now + 0.075;
            const osc2 = this.ctx.createOscillator();
            const gain2 = this.ctx.createGain();
            osc2.type = 'sine';
            osc2.frequency.setValueAtTime(1400, t2);
            gain2.gain.setValueAtTime(0.2, t2);
            gain2.gain.exponentialRampToValueAtTime(0.001, t2 + 0.075);
            osc2.connect(gain2);
            gain2.connect(this.ctx.destination);
            osc2.start(t2);
            osc2.stop(t2 + 0.075);
        } catch (e) {}
    }

    /**
     * Downsample Float32 audio to 16kHz using box-filter averaging (prevents aliasing)
     * and encode into Int16Array.
     */
    downsampleAndEncodePCM(inputBuffer, inSampleRate, outSampleRate) {
        let outputSamples;
        if (inSampleRate <= outSampleRate) {
            outputSamples = inputBuffer;
        } else {
            const ratio = inSampleRate / outSampleRate;
            const newLength = Math.floor(inputBuffer.length / ratio);
            outputSamples = new Float32Array(newLength);
            let offsetBuffer = 0;
            for (let i = 0; i < newLength; i++) {
                const nextOffsetBuffer = Math.round((i + 1) * ratio);
                let accum = 0;
                let count = 0;
                for (let j = offsetBuffer; j < nextOffsetBuffer && j < inputBuffer.length; j++) {
                    accum += inputBuffer[j];
                    count++;
                }
                outputSamples[i] = count > 0 ? accum / count : 0;
                offsetBuffer = nextOffsetBuffer;
            }
        }

        const pcm16 = new Int16Array(outputSamples.length);
        for (let i = 0; i < outputSamples.length; i++) {
            const s = Math.max(-1, Math.min(1, outputSamples[i]));
            pcm16[i] = s < 0 ? s * 0x8000 : s * 0x7FFF;
        }
        return pcm16;
    }

    arrayBufferToBase64(buffer) {
        let binary = '';
        const bytes = new Uint8Array(buffer);
        const len = bytes.byteLength;
        for (let i = 0; i < len; i++) {
            binary += String.fromCharCode(bytes[i]);
        }
        return btoa(binary);
    }
}
