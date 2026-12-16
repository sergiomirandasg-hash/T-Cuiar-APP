// "Bot WA" tab — port of WhatsAppBotTab.kt.
import { useEffect, useRef, useState } from 'react';
import type { BotChatMessage } from '../lib/types';
import { MAX_CONFIRMED } from '../lib/types';
import {
  buildFullInscriptionsWhatsAppList, buildPlayerStatusMessage, computeSaturdayDateString, copyToClipboard,
  openWhatsApp, whatsAppDirectUrl, whatsAppShareUrl,
} from '../lib/whatsapp';
import { usePadel } from '../state/PadelStore';
import { Dialog } from '../ui/Dialog';
import { Icon } from '../ui/Icon';
import { useToast } from '../ui/Toast';

export function BotTab() {
  const store = usePadel();
  const { botMessages: messages, isBotThinking, botError, players, courtMap, backend } = store;
  const toast = useToast();
  const [input, setInput] = useState('');
  const [showPaste, setShowPaste] = useState(false);
  const [pasted, setPasted] = useState('');
  const [showNotify, setShowNotify] = useState(false);
  const feedEnd = useRef<HTMLDivElement>(null);
  const saturdayDate = computeSaturdayDateString();

  useEffect(() => {
    feedEnd.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [messages.length, isBotThinking]);

  const send = () => {
    if (!input.trim() || isBotThinking) return;
    store.sendBotPrompt(input);
    setInput('');
  };

  const copy = async (text: string) => {
    toast((await copyToClipboard(text)) ? 'Mensagem copiada!' : 'Não foi possível copiar.');
  };

  return (
    <div className="bot-layout">
      <div className="card card-row wa-border">
        <span className="wa-avatar"><Icon name="chat" size={22} /></span>
        <div className="grow">
          <div className="label wa">BOT WHATSAPP • TÁ CUIAR</div>
          <div className="muted small">Lista & Confirmações de Sábado · {backend.bot.label}</div>
        </div>
        <button className="icon-btn" title="Limpar conversa" aria-label="Limpar conversa" onClick={store.clearBotHistory}>
          <Icon name="delete" className="coral" />
        </button>
      </div>

      <div className="chips scroll-x">
        <button className="chip" onClick={() => { setPasted(''); setShowPaste(true); }}><Icon name="paste" size={16} className="lime" /> Colar Lista WA</button>
        <button className="chip" disabled={isBotThinking} onClick={() => store.sendBotPrompt('Cria e formata a lista oficial de inscrições atualizada para enviar no grupo do WhatsApp.')}>
          <Icon name="numbered" size={16} className="wa" /> Criar Lista WA
        </button>
        <button className="chip" disabled={isBotThinking} onClick={() => store.sendBotPrompt('Verifica e informa quais jogadores estão confirmados para os jogos de sábado (Top 32) e quem está na reserva.')}>
          <Icon name="check" size={16} className="teal" /> Confirmados Sábado
        </button>
        <button className="chip chip-wa" onClick={() => setShowNotify(true)}><Icon name="send" size={16} /> Avisar ({players.length})</button>
      </div>

      {botError && (
        <div className="notice notice-error">
          <Icon name="warning" size={18} /><span className="grow">{botError}</span>
          <button className="icon-btn sm" aria-label="Fechar erro" onClick={store.dismissBotError}><Icon name="close" size={18} /></button>
        </div>
      )}

      <div className="chat-feed">
        {messages.length === 0 ? (
          <div className="empty">
            <Icon name="bot" size={52} className="wa" />
            <div className="strong">Assistente WhatsApp da Missa</div>
            <div className="muted small">
              Pede-me para inscrever jogadores, colar uma lista do WhatsApp, perguntar se alguém está confirmado para sábado
              (ex: "A Ana Silva joga sábado?") ou enviar atualizações diretas!
            </div>
          </div>
        ) : (
          messages.map((m) => <Bubble key={m.docId} msg={m} onCopy={copy} onSend={(t) => openWhatsApp(whatsAppShareUrl(t))} />)
        )}
        {isBotThinking && (
          <div className="thinking"><span className="spinner wa" /> Bot a processar lista e confirmações...</div>
        )}
        <div ref={feedEnd} />
      </div>

      <form className="composer" onSubmit={(e) => { e.preventDefault(); send(); }}>
        <textarea
          rows={1}
          value={input}
          placeholder="Ex: Inscreve Carlos (M) ou O Ivan joga sábado?"
          onChange={(e) => setInput(e.target.value)}
          onKeyDown={(e) => { if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); send(); } }}
        />
        <button type="submit" className="send-btn" disabled={isBotThinking || !input.trim()} aria-label="Enviar mensagem">
          <Icon name="send" />
        </button>
      </form>

      <Dialog open={showPaste} onClose={() => setShowPaste(false)} title={<span className="lime">Colar Lista do WhatsApp</span>}
        actions={<>
          <button className="btn btn-ghost" onClick={() => setShowPaste(false)}>Cancelar</button>
          <button className="btn btn-lime" disabled={!pasted.trim()} onClick={() => {
            store.sendBotPrompt(`Extrai e inscreve na lista de sábado todos estes jogadores da mensagem do WhatsApp:\n${pasted}`);
            setShowPaste(false);
          }}>Processar Lista</button>
        </>}>
        <p className="muted small">Cola aqui nomes ou mensagens do grupo WhatsApp. O Bot vai identificar automaticamente os nomes, categorias (M/F) e telefones e adicioná-los às inscrições.</p>
        <textarea className="input" rows={8} value={pasted} onChange={(e) => setPasted(e.target.value)} placeholder={'1. Ivan Silva 923200001\n2. Ana Costa (F)'} />
      </Dialog>

      <Dialog open={showNotify} onClose={() => setShowNotify(false)} wide
        title={<div><div className="wa strong">Notificações WhatsApp 🎾</div><div className="muted small">{saturdayDate}</div></div>}
        actions={<button className="btn btn-ghost lime" onClick={() => setShowNotify(false)}>Fechar</button>}>
        <button className="btn btn-wa btn-block" onClick={() => {
          openWhatsApp(whatsAppShareUrl(buildFullInscriptionsWhatsAppList(players, saturdayDate)));
          store.markPlayersNotified(players.slice(0, MAX_CONFIRMED).map((p) => p.docId));
        }}><Icon name="share" size={18} /> Enviar Lista Geral no Grupo WA</button>
        <hr />
        {players.length === 0 ? (
          <p className="muted">Sem jogadores inscritos ainda.</p>
        ) : (
          <ul className="notify-list">
            {players.map((p, idx) => {
              const confirmed = idx < MAX_CONFIRMED;
              const court = courtMap.get(p.docId);
              return (
                <li key={p.docId}>
                  <div className="grow min0">
                    <div className="strong ellipsis">{p.name}</div>
                    <div className={`small ${confirmed ? 'teal' : 'gold'}`}>
                      {confirmed ? `✅ Confirmado #${idx + 1}${court != null ? ` • Campo ${court}` : ''}` : `⏳ Reserva R${idx - 31}`}
                    </div>
                    {p.confirmedNotified && <div className="small wa">✓ Atualização enviada</div>}
                  </div>
                  <button className="icon-btn wa-bg" title="Enviar atualização WhatsApp" aria-label={`Enviar atualização WhatsApp a ${p.name}`}
                    onClick={() => {
                      const msg = buildPlayerStatusMessage(p, idx, court, p.fixedPartnerName, saturdayDate);
                      openWhatsApp(whatsAppDirectUrl(p.whatsappPhone, msg));
                      store.markPlayersNotified([p.docId]);
                    }}>
                    <Icon name="send" size={18} />
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </Dialog>
    </div>
  );
}

function Bubble({ msg, onCopy, onSend }: { msg: BotChatMessage; onCopy: (t: string) => void; onSend: (t: string) => void }) {
  const isUser = msg.sender === 'user';
  return (
    <div className={`bubble-row ${isUser ? 'from-user' : 'from-bot'}`}>
      <div className={`bubble ${isUser ? 'bubble-user' : 'bubble-bot'}`}>
        {msg.actionSummary && <div className="action-summary">⚡ {msg.actionSummary}</div>}
        <div className="pre">{msg.text}</div>
        {msg.whatsappBroadcastText && (
          <div className="broadcast">
            <div className="label wa">MENSAGEM WHATSAPP PRONTA:</div>
            <div className="pre broadcast-text">{msg.whatsappBroadcastText}</div>
            <div className="row gap">
              <button className="btn btn-outline btn-sm" onClick={() => onCopy(msg.whatsappBroadcastText!)}><Icon name="copy" size={14} /> Copiar</button>
              <button className="btn btn-wa btn-sm" onClick={() => onSend(msg.whatsappBroadcastText!)}><Icon name="send" size={14} /> WhatsApp</button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
