using UnityEngine;

public class BulletLogic : MonoBehaviour
{
	public AllReferencesManager localReferencesManager;

	[HideInInspector]
	public int ID = -1;

	[HideInInspector]
	public float penetration;

	private float penetrationEaten;

	private float exp;

	private float expMultiplayer = 0.25f;

	private Transform thisTr;

	private AIMovement triggerAIM;

	private void Awake()
	{
		thisTr = GetComponent<Transform>();
	}

	private void OnEnable()
	{
		penetration = localReferencesManager.statsManager.penetration;
		penetrationEaten = 0f;
	}

	private void OnTriggerEnter(Collider other)
	{
		if (other.CompareTag("Enemy"))
		{
			HandleEnemie(other);
		}
		else if (other.CompareTag("Player"))
		{
			HandlePlayer(other);
		}
		else if (other.CompareTag("Shape"))
		{
			HandleShape(other);
		}
		else if (other.CompareTag("Diamond"))
		{
			HandleDiamond(other);
		}
		else if (other.CompareTag("Bullet"))
		{
			HandleBullet(other);
		}
		else if (other.CompareTag("MobTriangle") || other.CompareTag("MobSquare"))
		{
			HandleMob(other);
		}
		else if (other.CompareTag("MultiplayerEnemie"))
		{
			HandleMultiplayerEnemie(other);
		}
		else if (other.CompareTag("MultiplayerBullet"))
		{
			HandleMultiplayerBullet(other);
		}
		else if (other.CompareTag("MultiplayerMob"))
		{
			HandleMultiplayerMob(other);
		}
	}

	private void HandleEnemie(Collider other)
	{
		triggerAIM = localReferencesManager.aiEnemies_Manager.EnemiesAI[other.transform.parent.name];
		if (triggerAIM != localReferencesManager.aiMovement)
		{
			exp = triggerAIM.referencesManager.statsManager.TakeDamage(localReferencesManager.statsManager.bulletDamage, other.transform.position - thisTr.position, 3f) * expMultiplayer;
			if (exp > 0f)
			{
				localReferencesManager.upgradeManager.EarnExp(exp);
				triggerAIM.Die();
			}
			CheckDisableBullet(3f);
		}
	}

	private void HandlePlayer(Collider other)
	{
		if (localReferencesManager.isAI)
		{
			exp = localReferencesManager.gameController.playerReferencesManager.statsManager.TakeDamage(localReferencesManager.statsManager.bulletDamage, other.transform.position - thisTr.position, 3f) * expMultiplayer;
			if (exp > 0f)
			{
				localReferencesManager.upgradeManager.EarnExp(exp);
				localReferencesManager.gameController.playerReferencesManager.playerMovement.Die();
			}
			CheckDisableBullet(3f);
		}
	}

	private void HandleShape(Collider other)
	{
		if (!AllReferencesManager.isMulti)
		{
			Vector3 direction = other.transform.position - thisTr.position;
			direction.y = 0f;
			exp = localReferencesManager.shapes_Manager.ShapesValues[other.name].shapeTakeDamage.TakeDamage(localReferencesManager.statsManager.bulletDamage);
			localReferencesManager.shapes_Manager.ShapesValues[other.name].shapeLogic.BoostSpeed(5f);
			localReferencesManager.shapes_Manager.ShapesValues[other.name].shapeLogic.MoveAwayFromShape(direction);
			if (exp > 0f)
			{
				localReferencesManager.upgradeManager.EarnExp(exp);
				if (localReferencesManager.isPlayer)
				{
					localReferencesManager.audio_Manager.Shape();
				}
			}
			CheckDisableBullet(1.5f);
		}
		else
		{
			localReferencesManager.multiplayerController.Send_HitShape(localReferencesManager.shapes_Manager.MPShapesTakeDamage[other.name].serverShape.ID, localReferencesManager.statsManager.bulletDamage, ID);
		}
	}

	private void HandleDiamond(Collider other)
	{
		if (localReferencesManager.isPlayer)
		{
			if (!AllReferencesManager.isMulti)
			{
				localReferencesManager.gameUi_Manager.Consumables++;
				localReferencesManager.particles_Manager.PlayDiamondParticle(other.transform.position);
				localReferencesManager.diamonds_Manager.SetDiamond(other.gameObject);
				localReferencesManager.audio_Manager.Consumable();
			}
			else
			{
				localReferencesManager.multiplayerController.Send_HitDiamond(localReferencesManager.diamonds_Manager.MPDiamondsLogic[other.name].serverDiamond.ID);
			}
		}
	}

	private void HandleBullet(Collider other)
	{
		if (localReferencesManager.gameController.bulletsInRoom[other.name].bulletLogic.localReferencesManager != localReferencesManager)
		{
			CheckDisableBullet(localReferencesManager.gameController.bulletsInRoom[other.name].bulletLogic.penetration);
		}
	}

	private void HandleMob(Collider other)
	{
		if (other.transform.parent != thisTr.parent)
		{
			CheckDisableBullet(localReferencesManager.gameController.mobsInRoom[other.name].bulletLogic.localReferencesManager.statsManager.penetration);
		}
	}

	private void HandleMultiplayerEnemie(Collider other)
	{
		Vector3 dir = other.transform.position - thisTr.position;
		dir.y = 0f;
		localReferencesManager.multiplayerController.Send_Damage(int.Parse(other.name), localReferencesManager.statsManager.bulletDamage, ID, dir);
	}

	private void HandleMultiplayerBullet(Collider other)
	{
		int num = -1;
		if (localReferencesManager.gameController.bulletsInRoom.ContainsKey(other.name))
		{
			num = localReferencesManager.gameController.bulletsInRoom[other.name].ID;
		}
		else if (localReferencesManager.gameController.mobsInRoom.ContainsKey(other.name))
		{
			num = localReferencesManager.gameController.mobsInRoom[other.name].ID;
		}
		if (num == -1)
		{
			DebugCanvas.Log("ERROR ON BULLET TRIGGER");
			return;
		}
		int iD = ID;
		localReferencesManager.multiplayerController.Send_BulletHitBullet(num, iD);
	}

	private void HandleMultiplayerMob(Collider other)
	{
		int bulletA = int.Parse(other.name);
		int iD = ID;
		localReferencesManager.multiplayerController.Send_BulletHitBullet(bulletA, iD);
	}

	private void CheckDisableBullet(float penetrationCost)
	{
		penetrationEaten += penetrationCost;
		if (penetrationEaten >= penetration)
		{
			DisableBullet();
		}
	}

	private void DisableBullet()
	{
		base.gameObject.SetActive(value: false);
	}
}
