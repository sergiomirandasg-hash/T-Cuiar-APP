// Gemini via Firebase AI Logic — web port of PadelWhatsAppBotEngine.kt
// (structured JSON output, primary model with a fallback on transient errors).

import type { FirebaseApp } from 'firebase/app';
import { AIError, GoogleAIBackend, Schema, ThinkingLevel, getAI, getGenerativeModel, type GenerativeModel } from 'firebase/ai';
import { SYSTEM_PROMPT, buildContextPrompt, parseDecision, type BotContext, type BotDecision, type BotEngine } from './botTypes';

const PRIMARY_TIMEOUT_MS = 25_000;
const FALLBACK_TIMEOUT_MS = 35_000;
const TRANSIENT_PHRASES = [
  'unavailable', 'overloaded', 'high demand', 'resource exhausted', 'resource_exhausted',
  'quota', 'rate limit', 'too many requests', 'deadline exceeded', 'timeout', 'timed out', 'aborted',
];

const botSchema = Schema.object({
  properties: {
    reply: Schema.string({
      description: 'Friendly, clear Portuguese (Angola/Portugal) reply to the user explaining the result, confirming player status, or summarizing list changes.',
    }),
    actionType: Schema.enumString({
      enum: ['NONE', 'ADD_PLAYERS', 'CHECK_STATUS', 'GENERATE_LIST', 'BROADCAST_CONFIRMATIONS'],
      description: "The action the app should execute based on the user's message.",
    }),
    playersToAdd: Schema.array({
      items: Schema.object({
        properties: {
          name: Schema.string({ description: 'Full name of the player to inscribe' }),
          category: Schema.enumString({
            enum: ['Masculino', 'Feminino'],
            description: 'Player category; infer Feminino for female names or (F)/♀ markers, otherwise Masculino',
          }),
          phone: Schema.string({ description: 'Optional WhatsApp phone number if provided in message', nullable: true }),
        },
        optionalProperties: ['phone'],
      }),
      description: 'Players extracted from the message when actionType is ADD_PLAYERS. Empty if none.',
      nullable: true,
    }),
    checkedPlayerName: Schema.string({
      description: "Player name whose Saturday confirmation status was queried when actionType is CHECK_STATUS.",
      nullable: true,
    }),
    whatsappBroadcastText: Schema.string({
      description: 'Ready-to-send WhatsApp message formatted with emojis, numbered confirmed list (1-32), reserves (R1+), or confirmation announcement.',
      nullable: true,
    }),
  },
  optionalProperties: ['playersToAdd', 'checkedPlayerName', 'whatsappBroadcastText'],
});

function isTransient(e: unknown): boolean {
  const status = e instanceof AIError ? e.customErrorData?.status : undefined;
  if (status === 429 || status === 503 || status === 504) return true;
  if (status === 400 || status === 401 || status === 403) return false;
  const message = (e instanceof Error ? e.message : String(e)).toLowerCase();
  if (message.includes('app check')) return false;
  return TRANSIENT_PHRASES.some((p) => message.includes(p));
}

export class GeminiBotEngine implements BotEngine {
  readonly label = 'Gemini (Firebase AI)';
  private primary: GenerativeModel;
  private fallback: GenerativeModel;

  constructor(app: FirebaseApp, primaryModel: string, fallbackModel: string) {
    const ai = getAI(app, { backend: new GoogleAIBackend() });
    const make = (model: string, thinkingLevel: string, timeout: number) =>
      getGenerativeModel(ai, {
        model,
        systemInstruction: SYSTEM_PROMPT,
        generationConfig: {
          responseMimeType: 'application/json',
          responseSchema: botSchema,
          maxOutputTokens: 4096,
          thinkingConfig: { thinkingLevel: thinkingLevel as (typeof ThinkingLevel)[keyof typeof ThinkingLevel] },
        },
      }, { timeout });
    this.primary = make(primaryModel, ThinkingLevel.LOW, PRIMARY_TIMEOUT_MS);
    this.fallback = make(fallbackModel, ThinkingLevel.MINIMAL, FALLBACK_TIMEOUT_MS);
  }

  async processMessage(ctx: BotContext): Promise<BotDecision> {
    const prompt = buildContextPrompt(ctx);
    let text: string;
    try {
      text = (await this.primary.generateContent(prompt)).response.text();
    } catch (e) {
      if (!isTransient(e)) throw e;
      console.warn('Primary model transient failure; falling back', e);
      text = (await this.fallback.generateContent(prompt)).response.text();
    }
    return parseDecision(text);
  }
}
