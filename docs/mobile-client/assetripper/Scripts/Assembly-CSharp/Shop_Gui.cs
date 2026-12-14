using System;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class Shop_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Shop Default Items")]
	public GameObject[] defaultItems;

	[Header("Shop Mask Items")]
	public ScrollRect maskScroll;

	public RectTransform scrollViewClassic;

	public RectTransform scrollViewLegendary;

	public RectTransform scrollViewHats;

	public RectTransform btn1_Row1;

	public RectTransform btn2_Row1;

	public RectTransform btn3_Row1;

	public RectTransform btn1_Row2;

	[Header("Buttons")]
	public Button back_Btn;

	public Button unlockClassic;

	public Button unlockLegendary;

	public Button unlockHats;

	[Header("Texts")]
	public TextMeshProUGUI title_Txt;

	public TextMeshProUGUI consumables_Txt;

	[Header("Values")]
	public Color failBuyStart;

	public Color failBuyTarget;

	public Vector2 btn_Size { get; set; }

	public float btnDiffY { get; set; }

	public float btn1PosX { get; set; }

	public float btn2PosX { get; set; }

	public float btn3PosX { get; set; }

	public float btnY { get; set; }

	public void InitializeButtonsValues()
	{
		btn_Size = btn1_Row1.rect.size;
		btnDiffY = Mathf.Abs(btn1_Row2.localPosition.y - btn1_Row1.localPosition.y);
		btn1PosX = btn1_Row1.localPosition.x;
		btn2PosX = btn2_Row1.localPosition.x;
		btn3PosX = btn3_Row1.localPosition.x;
		btnY = btn1_Row1.localPosition.y;
	}

	public void CloseDefault_Items()
	{
		GameObject[] array = defaultItems;
		foreach (GameObject gameObject in array)
		{
			gameObject.SetActive(value: false);
		}
	}
}
