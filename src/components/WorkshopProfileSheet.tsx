import React, { useEffect, useState } from 'react';
import { Shield, Store, X } from 'lucide-react';
import { AtelierSettings } from '../types';
import { PhotoCaptureInput } from './PhotoCaptureInput';

interface WorkshopProfileSheetProps {
  isOpen: boolean;
  settings: AtelierSettings;
  onSave: (next: AtelierSettings) => void;
  onOpenSecurity: () => void;
  onClose: () => void;
}

export const WorkshopProfileSheet: React.FC<WorkshopProfileSheetProps> = ({
  isOpen,
  settings,
  onSave,
  onOpenSecurity,
  onClose,
}) => {
  const [draft, setDraft] = useState<AtelierSettings>(settings);

  useEffect(() => {
    if (isOpen) {
      setDraft(settings);
    }
  }, [isOpen, settings]);

  if (!isOpen) return null;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const cleanedName = draft.workshopName.trim() || settings.workshopName;
    onSave({
      ...draft,
      workshopName: cleanedName,
      ownerName: draft.ownerName?.trim() || undefined,
      workshopPhone: draft.workshopPhone.trim(),
      workshopEmail: draft.workshopEmail?.trim() || undefined,
      workshopAddress: draft.workshopAddress.trim(),
    });
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-black/50 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-labelledby="workshop-profile-title"
    >
      <div className="w-full max-w-md max-h-[90dvh] flex flex-col rounded-t-3xl sm:rounded-2xl bg-white shadow-2xl overflow-hidden">
        <div className="flex items-center justify-between px-5 py-3.5 border-b border-stone-200 shrink-0">
          <div className="flex items-center gap-2">
            <Store className="h-5 w-5 text-[#1E3A5F]" />
            <h2
              id="workshop-profile-title"
              className="font-display text-lg font-semibold text-stone-900"
            >
              Mon atelier
            </h2>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Fermer"
            className="min-h-[44px] min-w-[44px] flex items-center justify-center rounded-xl text-stone-500 hover:bg-stone-100"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 overflow-y-auto p-5 space-y-4">
          <PhotoCaptureInput
            label="Logo de l’atelier (affiché en en-tête et sur les reçus PDF)"
            value={draft.workshopLogoUrl}
            onChange={(url) =>
              setDraft({ ...draft, workshopLogoUrl: url || undefined })
            }
            aspectClass="aspect-[16/9]"
          />

          <div>
            <label className="block text-xs font-semibold text-stone-700 mb-1">
              Nom de l’atelier *
            </label>
            <input
              type="text"
              required
              value={draft.workshopName}
              onChange={(e) => setDraft({ ...draft, workshopName: e.target.value })}
              placeholder="Ex : Atelier Couture Élégance"
              className="w-full min-h-[44px] rounded-xl border border-stone-300 px-3 text-sm"
            />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-stone-700 mb-1">
                Nom du gérant
              </label>
              <input
                type="text"
                value={draft.ownerName ?? ''}
                onChange={(e) => setDraft({ ...draft, ownerName: e.target.value })}
                placeholder="Ex : Amadou Koné"
                className="w-full min-h-[44px] rounded-xl border border-stone-300 px-3 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-stone-700 mb-1">
                Téléphone / WhatsApp
              </label>
              <input
                type="tel"
                value={draft.workshopPhone}
                onChange={(e) => setDraft({ ...draft, workshopPhone: e.target.value })}
                placeholder="+223 ..."
                className="w-full min-h-[44px] rounded-xl border border-stone-300 px-3 text-sm font-mono-num"
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label className="block text-xs font-semibold text-stone-700 mb-1">
                Email (optionnel)
              </label>
              <input
                type="email"
                value={draft.workshopEmail ?? ''}
                onChange={(e) => setDraft({ ...draft, workshopEmail: e.target.value })}
                placeholder="atelier@exemple.com"
                className="w-full min-h-[44px] rounded-xl border border-stone-300 px-3 text-sm"
              />
            </div>
            <div>
              <label className="block text-xs font-semibold text-stone-700 mb-1">
                Devise
              </label>
              <select
                value={draft.currency}
                onChange={(e) =>
                  setDraft({
                    ...draft,
                    currency: e.target.value as AtelierSettings['currency'],
                  })
                }
                className="w-full min-h-[44px] rounded-xl border border-stone-300 px-3 text-sm bg-white"
              >
                <option value="FCFA">FCFA</option>
                <option value="€">Euro (€)</option>
                <option value="MAD">Dirham (MAD)</option>
              </select>
            </div>
          </div>

          <div>
            <label className="block text-xs font-semibold text-stone-700 mb-1">
              Adresse / Quartier
            </label>
            <input
              type="text"
              value={draft.workshopAddress}
              onChange={(e) => setDraft({ ...draft, workshopAddress: e.target.value })}
              placeholder="Ex : Hippodrome, Rue 234, Bamako"
              className="w-full min-h-[44px] rounded-xl border border-stone-300 px-3 text-sm"
            />
          </div>

          <button
            type="submit"
            className="w-full min-h-[48px] rounded-xl bg-[#1E3A5F] text-white text-sm font-semibold hover:bg-[#162C49]"
          >
            Enregistrer le profil
          </button>

          <button
            type="button"
            onClick={() => {
              onClose();
              onOpenSecurity();
            }}
            className="w-full min-h-[44px] rounded-xl border border-stone-200 bg-stone-50 text-stone-700 text-xs font-semibold inline-flex items-center justify-center gap-1.5 hover:bg-stone-100"
          >
            <Shield className="h-4 w-4 text-[#1E3A5F]" />
            <span>Code PIN, sauvegarde &amp; licence</span>
          </button>
        </form>
      </div>
    </div>
  );
};
