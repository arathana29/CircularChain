import { useTranslation } from 'react-i18next';

/** Material names come from the database; the label is translated by code. */
export function useMaterialLabel() {
  const { t } = useTranslation();
  return (material) => {
    if (!material) return t('common.notAvailable');
    const code = material.code || material.materialCode;
    if (code && t(`materials.${code}`) !== `materials.${code}`) {
      return t(`materials.${code}`);
    }
    return material.name || material.materialName || code || '';
  };
}
