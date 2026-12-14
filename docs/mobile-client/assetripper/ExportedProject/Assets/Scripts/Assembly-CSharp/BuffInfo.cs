using System;
using UnityEngine;

[Serializable]
public class BuffInfo
{
	public int ID;

	public string title;

	public Sprite sprite;

	public BuffType type;

	[Header("STATS")]
	public float maxHealth;

	public float healthRegen;

	public float bodyDamange;

	public float bulletSpeed;

	public float bulletDamage;

	public float reload;

	public float movementSpeed;

	public float penetration;
}
