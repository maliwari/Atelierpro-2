import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  Calendar as CalendarIcon,
  Clock,
  MessageCircle,
  Package,
  Scissors,
  Users,
} from 'lucide-react';
import { AtelierDatabase, Order } from '../types';
import {
  buildWhatsAppUrl,
  formatDateFr,
  formatMoney,
  getOrderUrgency,
  openExternalLink,
} from '../utils/formatters';
import { ResilientImage } from './PhotoCaptureInput';

interface HomeAgendaViewProps {
  db: AtelierDatabase;
  onOpenOrder: (orderId: string) => void;
  onNavigateTab: (tab: string) => void;
  onOpenOrdersFiltered?: (filter: string) => void;
  onOpenProfile?: () => void;
}

export const HomeAgendaView: React.FC<HomeAgendaViewProps> = ({
  db,
  onOpenOrder,
  onNavigateTab,
  onOpenOrdersFiltered,
  onOpenProfile,
}) => {
  const todayISO = useMemo(() => new Date().toISOString().split('T')[0], []);
  const [selectedDate, setSelectedDate] = useState<string>(todayISO);
  const [showDatePicker, setShowDatePicker] = useState<boolean>(false);
  const [mobileSection, setMobileSection] = useState<'agenda' | 'urgences' | 'stocks'>('agenda');

  const activeOrders = useMemo(
    () => db.orders.filter((o) => o.status !== 'Livré'),
    [db.orders]
  );

  const urgentOrders = useMemo(() => {
    return activeOrders
      .map((order) => ({ order, urgency: getOrderUrgency(order) }))
      .filter((x) => x.urgency.level === 'overdue' || x.urgency.level === 'urgent_48h')
      .sort((a, b) => a.urgency.daysDiff - b.urgency.daysDiff);
  }, [activeOrders]);

  const lowStockItems = useMemo(
    () => db.inventory.filter((i) => i.quantityInStock <= i.criticalThreshold),
    [db.inventory]
  );

  // Events on selectedDate (fittings or deliveries)
  const dayEvents = useMemo(() => {
    const list: { order: Order; eventType: 'Essayage' | 'Livraison' }[] = [];
    db.orders.forEach((order) => {
      if (order.fittingDate === selectedDate) {
        list.push({ order, eventType: 'Essayage' });
      }
      if (order.deliveryDate === selectedDate) {
        list.push({ order, eventType: 'Livraison' });
      }
    });
    return list;
  }, [db.orders, selectedDate]);

  const readyCount = activeOrders.filter((o) => o.status === 'Prêt').length;

  return (
    <div className="space-y-3.5 sm:space-y-5 pb-2">
      {/* Compact Header */}
      <section className="flex items-center justify-between gap-2 border-b border-stone-200 pb-2.5 sm:pb-4">
        <button
          type="button"
          onClick={onOpenProfile}
          className={`min-w-0 flex items-center gap-2.5 text-left ${onOpenProfile ? 'hover:opacity-80 transition-opacity' : ''}`}
        >
          {db.settings.workshopLogoUrl && (
            <img
              src={db.settings.workshopLogoUrl}
              alt={db.settings.workshopName}
              className="hidden sm:block h-10 w-10 rounded-xl object-cover border border-stone-200 shrink-0"
            />
          )}
          <div className="min-w-0">
            <h1 className="font-display text-xl sm:text-3xl font-semibold text-stone-900 truncate">
              {db.settings.workshopName}
            </h1>
            <p className="text-[11px] sm:text-xs font-medium text-stone-500">
              {formatDateFr(todayISO)}
              {db.settings.ownerName ? ` · ${db.settings.ownerName}` : ''}
            </p>
          </div>
        </button>
        <button
          type="button"
          onClick={() => (onOpenOrdersFiltered ? onOpenOrdersFiltered('actives') : onNavigateTab('commandes'))}
          className="lg:hidden text-xs font-semibold text-[#1E3A5F] whitespace-nowrap shrink-0 min-h-[36px] px-2"
        >
          Tout voir →
        </button>
      </section>

      {/* Compact 2x2 Shortcut KPI Buttons */}
      <section className="grid grid-cols-2 lg:grid-cols-4 gap-2.5 sm:gap-3">
        <button
          type="button"
          onClick={() => (onOpenOrdersFiltered ? onOpenOrdersFiltered('actives') : onNavigateTab('commandes'))}
          className="text-left rounded-2xl border border-stone-200 bg-white px-3 py-2.5 sm:p-4 hover:border-[#1E3A5F]/40 active:scale-[0.99] transition-all"
        >
          <div className="flex items-center justify-between text-stone-500">
            <span className="text-[11px] sm:text-xs font-medium truncate">En cours</span>
            <Scissors className="h-3.5 w-3.5 sm:h-4 sm:w-4 text-[#1E3A5F] shrink-0" />
          </div>
          <div className="flex items-baseline justify-between gap-2 mt-1">
            <p className="font-mono-num text-xl sm:text-2xl font-bold text-stone-900 leading-none">
              {activeOrders.length}
            </p>
            <p className="text-[11px] text-stone-500 truncate">{readyCount} prête(s)</p>
          </div>
        </button>

        <button
          type="button"
          onClick={() => (onOpenOrdersFiltered ? onOpenOrdersFiltered('urgentes') : onNavigateTab('commandes'))}
          className={`text-left rounded-2xl border bg-white px-3 py-2.5 sm:p-4 active:scale-[0.99] transition-all ${
            urgentOrders.length > 0
              ? 'border-red-200 hover:border-red-300'
              : 'border-stone-200 hover:border-stone-300'
          }`}
        >
          <div className="flex items-center justify-between text-stone-500">
            <span className="text-[11px] sm:text-xs font-medium truncate">Urgences</span>
            <AlertTriangle
              className={`h-3.5 w-3.5 sm:h-4 sm:w-4 shrink-0 ${
                urgentOrders.length > 0 ? 'text-red-700' : 'text-stone-400'
              }`}
            />
          </div>
          <div className="flex items-baseline justify-between gap-2 mt-1">
            <p
              className={`font-mono-num text-xl sm:text-2xl font-bold leading-none ${
                urgentOrders.length > 0 ? 'text-red-700' : 'text-stone-900'
              }`}
            >
              {urgentOrders.length}
            </p>
            <p className="text-[11px] text-stone-500 truncate">
              {urgentOrders.filter((u) => u.urgency.level === 'overdue').length} retard
            </p>
          </div>
        </button>

        <button
          type="button"
          onClick={() => onNavigateTab('mercerie')}
          className={`text-left rounded-2xl border bg-white px-3 py-2.5 sm:p-4 active:scale-[0.99] transition-all ${
            lowStockItems.length > 0
              ? 'border-amber-200 hover:border-amber-300'
              : 'border-stone-200 hover:border-stone-300'
          }`}
        >
          <div className="flex items-center justify-between text-stone-500">
            <span className="text-[11px] sm:text-xs font-medium truncate">Stock bas</span>
            <Package
              className={`h-3.5 w-3.5 sm:h-4 sm:w-4 shrink-0 ${
                lowStockItems.length > 0 ? 'text-amber-700' : 'text-stone-400'
              }`}
            />
          </div>
          <div className="flex items-baseline justify-between gap-2 mt-1">
            <p
              className={`font-mono-num text-xl sm:text-2xl font-bold leading-none ${
                lowStockItems.length > 0 ? 'text-amber-700' : 'text-stone-900'
              }`}
            >
              {lowStockItems.length}
            </p>
            <p className="text-[11px] text-stone-500 truncate">Mercerie</p>
          </div>
        </button>

        <button
          type="button"
          onClick={() => onNavigateTab('clients')}
          className="text-left rounded-2xl border border-stone-200 bg-white px-3 py-2.5 sm:p-4 hover:border-[#1E3A5F]/40 active:scale-[0.99] transition-all"
        >
          <div className="flex items-center justify-between text-stone-500">
            <span className="text-[11px] sm:text-xs font-medium truncate">Clients</span>
            <Users className="h-3.5 w-3.5 sm:h-4 sm:w-4 text-[#1E3A5F] shrink-0" />
          </div>
          <div className="flex items-baseline justify-between gap-2 mt-1">
            <p className="font-mono-num text-xl sm:text-2xl font-bold text-stone-900 leading-none">
              {db.clients.length}
            </p>
            <p className="text-[11px] text-stone-500 truncate">{db.models.length} mod.</p>
          </div>
        </button>
      </section>

      {/* Mobile Compact Section Switcher (avoids long scrolling) */}
      <div className="lg:hidden grid grid-cols-3 gap-1 p-1 rounded-xl bg-stone-200/70">
        {[
          { id: 'agenda', label: `Agenda (${dayEvents.length})` },
          { id: 'urgences', label: `Urgences (${urgentOrders.length})` },
          { id: 'stocks', label: `Stocks (${lowStockItems.length})` },
        ].map((sec) => {
          const active = mobileSection === sec.id;
          return (
            <button
              key={sec.id}
              type="button"
              onClick={() => setMobileSection(sec.id as typeof mobileSection)}
              className={`min-h-[38px] rounded-lg px-2 text-xs font-semibold whitespace-nowrap transition-colors ${
                active ? 'bg-white text-[#1E3A5F] shadow-xs' : 'text-stone-600'
              }`}
            >
              {sec.label}
            </button>
          );
        })}
      </div>

      {/* Main Split: 1 focused panel on mobile, 2 columns on desktop */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-4 lg:gap-6 items-start">
        {/* Agenda */}
        <section
          className={`${
            mobileSection === 'agenda' ? 'block' : 'hidden lg:block'
          } lg:col-span-7 rounded-2xl border border-stone-200 bg-white p-3.5 sm:p-5 space-y-3`}
        >
          <div className="space-y-2.5 pb-2.5 border-b border-stone-200">
            <div className="flex items-center justify-between gap-2">
              <div className="min-w-0">
                <h2 className="text-sm sm:text-base font-semibold text-stone-900 truncate">
                  Prévu le {formatDateFr(selectedDate)}
                </h2>
                <p className="text-xs font-mono-num text-stone-500 mt-0.5">
                  {dayEvents.length} échéance(s)
                </p>
              </div>

              <div className="flex items-center gap-1.5 shrink-0">
                {selectedDate !== todayISO && (
                  <button
                    type="button"
                    onClick={() => {
                      setSelectedDate(todayISO);
                      setShowDatePicker(false);
                    }}
                    className="min-h-[36px] px-2.5 rounded-xl text-xs font-semibold text-[#1E3A5F] hover:bg-stone-100 transition-colors whitespace-nowrap"
                  >
                    Aujourd’hui
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => setShowDatePicker((prev) => !prev)}
                  className={`min-h-[36px] inline-flex items-center gap-1.5 px-3 rounded-xl border text-xs font-semibold transition-colors whitespace-nowrap ${
                    showDatePicker
                      ? 'border-[#1E3A5F] bg-[#1E3A5F] text-white'
                      : 'border-stone-200 bg-stone-50 hover:bg-stone-100 text-stone-800'
                  }`}
                >
                  <CalendarIcon className="h-3.5 w-3.5 shrink-0" />
                  <span>{showDatePicker ? 'Fermer' : 'Choisir date'}</span>
                </button>
              </div>
            </div>

            {showDatePicker && (
              <div className="flex items-center gap-2 rounded-xl bg-stone-50 border border-stone-200 p-2">
                <input
                  type="date"
                  value={selectedDate}
                  onChange={(e) => {
                    if (e.target.value) {
                      setSelectedDate(e.target.value);
                      setShowDatePicker(false);
                    }
                  }}
                  aria-label="Choisir une date précise"
                  className="flex-1 min-h-[38px] rounded-lg border border-stone-300 bg-white px-2.5 text-sm text-stone-900 focus:outline-none focus:ring-2 focus:ring-[#1E3A5F]/20 focus:border-[#1E3A5F]"
                />
                {selectedDate !== todayISO && (
                  <button
                    type="button"
                    onClick={() => {
                      setSelectedDate(todayISO);
                      setShowDatePicker(false);
                    }}
                    className="min-h-[38px] px-3 rounded-lg border border-stone-200 bg-white text-xs font-semibold text-[#1E3A5F] hover:bg-stone-100 whitespace-nowrap"
                  >
                    Aujourd’hui
                  </button>
                )}
              </div>
            )}
          </div>

          {/* Events for selected date */}
          <div>

            {dayEvents.length === 0 ? (
              <div className="rounded-xl bg-stone-50 border border-stone-200/70 p-4 text-center text-sm text-stone-500">
                Aucun essayage ni livraison prévu pour cette date.
              </div>
            ) : (
              <div className="divide-y divide-stone-100">
                {dayEvents.map(({ order, eventType }, i) => {
                  const client = db.clients.find((c) => c.id === order.clientId);
                  const model = db.models.find((m) => m.id === order.modelId);
                  return (
                    <button
                      key={`${order.id}-${eventType}-${i}`}
                      type="button"
                      onClick={() => onOpenOrder(order.id)}
                      className="w-full min-h-[60px] py-3 flex items-center justify-between gap-3 text-left hover:bg-stone-50 px-2 rounded-xl transition-colors"
                    >
                      <div className="flex items-center gap-3 min-w-0">
                        <ResilientImage
                          src={order.fabricPhotoUrl || model?.photoUrl}
                          alt={model?.name || 'Modèle'}
                          className="h-11 w-11 rounded-xl object-cover shrink-0 border border-stone-200"
                        />
                        <div className="min-w-0">
                          <p className="text-sm font-semibold text-stone-900 truncate">
                            {client?.fullName || 'Client'}
                          </p>
                          <p className="text-xs text-stone-500 truncate">
                            {eventType} · {model?.name} · {order.status}
                          </p>
                        </div>
                      </div>
                      <span className="font-mono-num text-xs font-semibold text-[#1E3A5F] shrink-0">
                        {order.reference}
                      </span>
                    </button>
                  );
                })}
              </div>
            )}
          </div>
        </section>

        {/* Right Column: Priority Alerts & Low Stock */}
        <div
          className={`${
            mobileSection === 'urgences' || mobileSection === 'stocks' ? 'block' : 'hidden lg:block'
          } lg:col-span-5 space-y-4 lg:space-y-6`}
        >
          <section
            className={`${
              mobileSection === 'urgences' ? 'block' : 'hidden lg:block'
            } rounded-2xl border border-stone-200 bg-white p-3.5 sm:p-5`}
          >
            <div className="flex items-center justify-between mb-2.5">
              <div className="flex items-center gap-2">
                <Clock className="h-4 w-4 sm:h-5 sm:w-5 text-red-700" />
                <h2 className="font-display text-base sm:text-lg font-semibold text-stone-900">
                  Livraisons prioritaires
                </h2>
              </div>
              <span className="text-[11px] text-stone-500 whitespace-nowrap">Retards &amp; 48h</span>
            </div>

            {urgentOrders.length === 0 ? (
              <p className="text-sm text-stone-500 py-3">
                Toutes les commandes sont dans les délais.
              </p>
            ) : (
              <div className="divide-y divide-stone-100">
                {urgentOrders.map(({ order, urgency }) => {
                  const client = db.clients.find((c) => c.id === order.clientId);
                  const model = db.models.find((m) => m.id === order.modelId);
                  const balance = Math.max(0, order.totalPrice - order.advancePaid);
                  const sendQuickWa = () => {
                    if (!client) return;
                    const tpl = order.status === 'Prêt' ? 'pret' : 'essayage';
                    openExternalLink(
                      buildWhatsAppUrl(client.phone, tpl, {
                        clientName: client.fullName,
                        workshopName: db.settings.workshopName,
                        modelName: model?.name,
                        reference: order.reference,
                        deliveryDate: order.deliveryDate,
                        fittingDate: order.fittingDate,
                        balanceDue: balance,
                        currency: db.settings.currency,
                      })
                    );
                  };
                  const shortUrgencyLabel =
                    urgency.level === 'overdue'
                      ? `Retard ${Math.abs(urgency.daysDiff)}j`
                      : urgency.daysDiff === 0
                      ? 'Aujourd’hui'
                      : `Sous ${Math.max(1, urgency.daysDiff) * 24}h`;

                  return (
                    <div
                      key={order.id}
                      className="py-2.5 flex items-center gap-2.5 hover:bg-stone-50 px-1 rounded-xl transition-colors"
                    >
                      <button
                        type="button"
                        onClick={() => onOpenOrder(order.id)}
                        className="flex-1 min-w-0 text-left space-y-0.5 min-h-[48px]"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex items-center gap-1.5 min-w-0">
                            <AlertTriangle
                              className={`h-3.5 w-3.5 shrink-0 ${
                                urgency.level === 'overdue' ? 'text-red-700' : 'text-amber-700'
                              }`}
                            />
                            <span
                              className={`text-xs font-semibold whitespace-nowrap ${
                                urgency.level === 'overdue' ? 'text-red-700' : 'text-amber-800'
                              }`}
                            >
                              {shortUrgencyLabel}
                            </span>
                            <span className="text-stone-300">·</span>
                            <span className="text-xs text-stone-500 truncate">{order.status}</span>
                          </div>
                          <span className="font-mono-num text-[11px] font-medium text-stone-600 whitespace-nowrap shrink-0">
                            {formatDateFr(order.deliveryDate)}
                          </span>
                        </div>
                        <p className="text-sm font-semibold text-stone-900 truncate">
                          {client?.fullName} — {model?.name}
                        </p>
                        {balance > 0 && (
                          <p className="font-mono-num text-[11px] text-stone-500">
                            Reste {formatMoney(balance, db.settings.currency)}
                          </p>
                        )}
                      </button>
                      {client?.phone && (
                        <button
                          type="button"
                          onClick={sendQuickWa}
                          title={order.status === 'Prêt' ? 'Prévenir que la tenue est prête' : 'Relancer sur WhatsApp'}
                          aria-label={`Contacter ${client.fullName} sur WhatsApp`}
                          className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl border border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100 shrink-0"
                        >
                          <MessageCircle className="h-4 w-4" />
                        </button>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </section>

          <section
            className={`${
              mobileSection === 'stocks' ? 'block' : 'hidden lg:block'
            } rounded-2xl border border-stone-200 bg-white p-3.5 sm:p-5`}
          >
            <div className="flex items-center justify-between mb-2.5">
              <div className="flex items-center gap-2">
                <Package className="h-4 w-4 sm:h-5 sm:w-5 text-amber-700" />
                <h2 className="font-display text-base sm:text-lg font-semibold text-stone-900">
                  Stocks mercerie bas
                </h2>
              </div>
              <button
                type="button"
                onClick={() => onNavigateTab('mercerie')}
                className="text-xs font-semibold text-[#1E3A5F] hover:underline min-h-[36px] px-2 whitespace-nowrap shrink-0"
              >
                Gérer →
              </button>
            </div>

            {lowStockItems.length === 0 ? (
              <p className="text-sm text-stone-500 py-2">
                Tous les articles de mercerie sont au-dessus du seuil critique.
              </p>
            ) : (
              <div className="divide-y divide-stone-100">
                {lowStockItems.map((item) => (
                  <div
                    key={item.id}
                    className="py-2.5 flex items-center justify-between gap-2 text-sm"
                  >
                    <div className="min-w-0">
                      <p className="font-medium text-stone-900 truncate">{item.name}</p>
                      <p className="text-xs text-stone-500">
                        Seuil critique : {item.criticalThreshold} {item.unit}(s)
                      </p>
                    </div>
                    <span className="font-mono-num text-sm font-bold text-amber-800 shrink-0">
                      {item.quantityInStock} {item.unit}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </section>
        </div>
      </div>
    </div>
  );
};
