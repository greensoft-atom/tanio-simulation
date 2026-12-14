using UnityEngine;

public class BaseUpgrade : ScriptableObject
{
	[Header("VALUES")]
	public string parent;

	public string title;

	public Sprite sprite;

	[Header("BASE STATS")]
	public float maxHealth = 60f;

	public float healthRegen = 3f;

	public float bodyDamange = 5f;

	public float bulletSpeed = 9f;

	public float bulletDamage = 7f;

	public float reload = 1.5f;

	public float movementSpeed = 25f;

	public float penetration = 1f;

	[Header("UPGRADE STATS")]
	public float upgradeMaxHealth = 20f;

	public float upgradeHealthRegen = 0.5f;

	public float upgradeBodyDamange = 3f;

	public float upgradeBulletSpeed = 1f;

	public float upgradeBulletDamage = 3f;

	public float upgradeReload = 0.2f;

	public float upgradeMovementSpeed = 1f;

	public float upgradePenetration = 0.5f;

	[Header("OTHER STATS")]
	public float shootForce = 1.5f;

	public float FOV = 60f;

	public CannonType cannonType;

	[Header("FOR MOB GEN ONLY")]
	public MobType mobType;
}
