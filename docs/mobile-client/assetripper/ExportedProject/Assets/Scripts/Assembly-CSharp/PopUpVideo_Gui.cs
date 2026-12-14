using System;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

[Serializable]
public class PopUpVideo_Gui
{
	[Header("Panels")]
	public GameObject parent;

	public GameObject panel;

	[Header("Buttons")]
	public Button yes_Button;

	public Button no_Button;

	[Header("Texts")]
	public TextMeshProUGUI title_Text;

	public TextMeshProUGUI info_Text;

	[Header("Image")]
	public Image parent_Image;
}
