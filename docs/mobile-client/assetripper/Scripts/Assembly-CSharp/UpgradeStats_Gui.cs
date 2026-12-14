using System;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class UpgradeStats_Gui
{
	[Serializable]
	public class UpgradesValues
	{
		public GameObject Panel;

		[HideInInspector]
		public Button upgrade_Btn;

		[HideInInspector]
		public TextMeshProUGUI info_Txt;

		[HideInInspector]
		public TextMeshProUGUI price_Txt;

		[HideInInspector]
		public Image check_Img;

		public void InitValues()
		{
			Transform[] componentsInChildren = Panel.GetComponentsInChildren<Transform>(includeInactive: true);
			upgrade_Btn = componentsInChildren[3].GetComponent<Button>();
			info_Txt = componentsInChildren[2].GetComponent<TextMeshProUGUI>();
			price_Txt = componentsInChildren[4].GetComponent<TextMeshProUGUI>();
			check_Img = componentsInChildren[6].GetComponent<Image>();
		}
	}

	[Header("Panels")]
	public GameObject thisPanel;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	public CanvasGroup[] StarsCanvasGroup;

	[Header("Upgrades Values")]
	public UpgradesValues HealthValues;

	public UpgradesValues HealValues;

	public UpgradesValues SpeedValues;

	public UpgradesValues BodyDamageValues;

	public UpgradesValues DamageValues;

	public UpgradesValues AttackSpeedValues;

	public UpgradesValues BulletSpeedValues;

	public UpgradesValues BulletPenetrationValues;

	[Header("Buttons")]
	public Button maxStats_Btn;

	public Button back_Btn;

	[Header("Texts")]
	public TextMeshProUGUI consumables_Txt;

	[Header("Values")]
	public BaseUpgrade simpleCannon;
}
