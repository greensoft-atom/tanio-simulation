using System;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class GameOver_Gui
{
	[Header("Panels")]
	public GameObject thisPanel;

	public RectTransform thisRect;

	public GameObject HighScore;

	[Header("Canvas Groups")]
	public CanvasGroup thisCanvasGroup;

	[Header("Buttons")]
	public Button restart_Btn;

	public Button menu_Btn;

	public Button rate_Btn;

	public Button share_Btn;

	public Button consumables_Btn;

	public Button revive_Btn;

	[Header("Images")]
	public Image difficultyImage;

	[Header("Texts")]
	public TextMeshProUGUI score_Txt;

	public TextMeshProUGUI bestScore_Txt;

	public TextMeshProUGUI consumablesNumber_Txt;

	[Header("Values")]
	public Sprite beginner;

	public Sprite intermediate;

	public Sprite ranked;

	[Range(0f, 1f)]
	public float alphaAdButtons;

	public int finalReward;

	public void SetRewardNumber(float score)
	{
		float num = 0.001f;
		int num2 = 10;
		int num3 = 40;
		finalReward = (int)(score * num);
		if (finalReward < num2)
		{
			finalReward = num2;
		}
		else if (finalReward > num3)
		{
			finalReward = num3;
		}
		consumablesNumber_Txt.text = "+" + finalReward;
	}
}
