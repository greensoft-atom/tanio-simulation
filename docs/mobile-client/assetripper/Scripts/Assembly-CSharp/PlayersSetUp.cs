using System;
using UnityEngine;

[Serializable]
public class PlayersSetUp
{
	[Header("Values")]
	public string columnName;

	public string status;

	public int price;

	public RotateType rotateType;

	[Header("Component Values")]
	public Material material;

	public Material materialBody;

	public Sprite shopSprite;
}
