using UnityEngine;

public class TriggerDetection : MonoBehaviour
{
	public AllReferencesManager localReferencesManager;

	private void OnTriggerEnter(Collider other)
	{
		if (other.gameObject == base.gameObject)
		{
			return;
		}
		if (other.CompareTag("Shape"))
		{
			if (localReferencesManager.isPlayer)
			{
				localReferencesManager.audio_Manager.Impact();
			}
			Vector3 vector = localReferencesManager.thisTr.position - other.transform.position;
			vector.y = 0f;
			if (!AllReferencesManager.isMulti)
			{
				float num = localReferencesManager.shapes_Manager.ShapesValues[other.name].shapeTakeDamage.TakeDamage(localReferencesManager.statsManager.bodyDamange);
				if (num > 0f)
				{
					localReferencesManager.upgradeManager.EarnExp(num);
					if (localReferencesManager.isPlayer)
					{
						localReferencesManager.audio_Manager.Shape();
					}
				}
				localReferencesManager.shapes_Manager.ShapesValues[other.name].shapeLogic.BoostSpeed(5f);
				localReferencesManager.shapes_Manager.ShapesValues[other.name].shapeLogic.MoveAwayFromShape(-vector);
			}
			else
			{
				localReferencesManager.multiplayerController.Send_HitShape(int.Parse(other.name), localReferencesManager.statsManager.bodyDamange, -1);
			}
			if (!(localReferencesManager.statsManager.TakeDamage(3f, vector, 10f) > 0f))
			{
				return;
			}
			if (localReferencesManager.isPlayer)
			{
				if (AllReferencesManager.isMulti)
				{
					localReferencesManager.multiplayerController.Send_Died(-1, 0);
				}
				localReferencesManager.playerMovement.Die();
			}
			else if (localReferencesManager.isAI)
			{
				localReferencesManager.aiMovement.Die();
			}
		}
		else if (other.CompareTag("Enemy"))
		{
			if (localReferencesManager.isPlayer)
			{
				localReferencesManager.audio_Manager.Impact();
			}
			Vector3 vector2 = localReferencesManager.thisTr.position - other.transform.position;
			vector2.y = 0f;
			float num2 = localReferencesManager.aiEnemies_Manager.EnemiesAI[other.transform.parent.name].referencesManager.statsManager.TakeDamage(localReferencesManager.statsManager.bodyDamange, -vector2, 10f);
			if (num2 > 0f)
			{
				localReferencesManager.upgradeManager.EarnExp(num2);
				localReferencesManager.aiEnemies_Manager.EnemiesAI[other.transform.parent.name].Die();
			}
		}
		else if (other.CompareTag("Player"))
		{
			Vector3 vector3 = localReferencesManager.thisTr.position - other.transform.position;
			vector3.y = 0f;
			float num3 = localReferencesManager.gameValues_Manager.playerMovement.referencesManager.statsManager.TakeDamage(localReferencesManager.statsManager.bodyDamange, -vector3, 10f);
			if (num3 > 0f)
			{
				localReferencesManager.upgradeManager.EarnExp(num3);
				localReferencesManager.gameValues_Manager.playerMovement.Die();
			}
		}
		else if (other.CompareTag("MultiplayerEnemie"))
		{
			if (localReferencesManager.isPlayer)
			{
				localReferencesManager.audio_Manager.Impact();
			}
			Vector3 vector4 = localReferencesManager.thisTr.position - other.transform.position;
			vector4.y = 0f;
			localReferencesManager.multiplayerController.Send_CrashEnemy(int.Parse(other.name), localReferencesManager.statsManager.bodyDamange, -vector4);
		}
		else if (other.CompareTag("Diamond") && AllReferencesManager.isMulti)
		{
			localReferencesManager.multiplayerController.Send_HitDiamond(localReferencesManager.diamonds_Manager.MPDiamondsLogic[other.name].serverDiamond.ID);
		}
	}
}
